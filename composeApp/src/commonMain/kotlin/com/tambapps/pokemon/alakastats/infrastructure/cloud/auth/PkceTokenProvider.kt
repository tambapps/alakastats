package com.tambapps.pokemon.alakastats.infrastructure.cloud.auth

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import com.tambapps.pokemon.alakastats.infrastructure.cloud.CloudError
import com.tambapps.pokemon.alakastats.infrastructure.security.SecureStore
import io.ktor.http.Parameters
import io.ktor.http.URLBuilder
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * An OAuth client of the Google Cloud project
 * @param secret only for a desktop client, whose secret Google asks though an installed app can't keep one
 */
data class GoogleOAuthClientId(val id: String, val secret: String? = null)

/**
 * What Google answered
 * @param redirectUri the one Google was given
 * @param parameters the ones Google added to it
 */
class AuthorizationCallback(val redirectUri: String, val parameters: Parameters)

/**
 * OAuth 2.0 authorization code flow with PKCE, for the platforms without a Google library for it. The refresh token is
 * kept in the secure storage, the access token only in memory. The platform shows Google's page
 */
abstract class PkceTokenProvider(
    private val oAuthClient: GoogleOAuthClient,
    private val secureStore: SecureStore,
    private val clock: Clock = Clock.System,
) : OAuthTokenProvider {

    private val mutex = Mutex()
    private var accessToken: String? = null
    private var expiresAt: Instant = Instant.DISTANT_PAST

    /** Null if the build has none */
    protected abstract val clientId: GoogleOAuthClientId?

    /**
     * Shows Google's page and waits for its answer
     * @param authUrl gives the page's URL, from the URI Google must redirect to
     */
    protected abstract suspend fun requestAuthorization(authUrl: (redirectUri: String) -> String): Either<CloudError, AuthorizationCallback>

    protected abstract fun secureRandomBytes(size: Int): ByteArray

    protected abstract fun sha256(input: ByteArray): ByteArray

    override suspend fun accessToken(interactive: Boolean, scopes: Set<String>): Either<CloudError, String> = mutex.withLock {
        val refreshToken = secureStore.get(REFRESH_TOKEN_KEY)
        // the tokens give access to every scope granted so far
        val hasScopes = refreshToken != null && grantedScopes().containsAll(scopes)
        val current = accessToken
        if (hasScopes && current != null && clock.now() < expiresAt - EXPIRY_MARGIN) return current.right()
        val clientId = clientId ?: return CloudError.Unknown("Google Drive isn't configured in this build").left()

        if (refreshToken != null && hasScopes) {
            when (val refreshed = oAuthClient.refresh(clientId, refreshToken)) {
                is Either.Right -> return store(refreshed.value)
                is Either.Left -> when (refreshed.value) {
                    // the user revoked the access: the refresh token is useless now
                    is CloudError.AccessRevoked -> secureStore.delete(REFRESH_TOKEN_KEY)
                    else -> return refreshed.value.left()
                }
            }
            if (!interactive) return CloudError.AccessRevoked().left()
        }
        if (!interactive) return CloudError.NeedsUserInteraction().left()
        // the scopes already granted are kept: the new refresh token covers them all
        val response = authorizeInteractively(clientId, scopes + grantedScopes()).getOrElse { return it.left() }
        store(response)
    }

    private fun grantedScopes(): Set<String> {
        val stored = secureStore.get(GRANTED_SCOPES_KEY)
            ?: return if (secureStore.get(REFRESH_TOKEN_KEY) != null) PRIVATE_SYNC_SCOPES else emptySet()
        return stored.split(' ').filter { it.isNotBlank() }.toSet()
    }

    override suspend fun invalidate(token: String) = mutex.withLock {
        if (accessToken == token) {
            accessToken = null
            expiresAt = Instant.DISTANT_PAST
        }
    }

    override suspend fun signOut() = mutex.withLock {
        val token = secureStore.get(REFRESH_TOKEN_KEY) ?: accessToken
        secureStore.delete(REFRESH_TOKEN_KEY)
        secureStore.delete(GRANTED_SCOPES_KEY)
        accessToken = null
        expiresAt = Instant.DISTANT_PAST
        token?.let { oAuthClient.revoke(it) }
        Unit
    }

    private fun store(response: GoogleTokenResponse): Either<CloudError, String> {
        response.refreshToken?.let { secureStore.set(REFRESH_TOKEN_KEY, it) }
        response.scope?.let { secureStore.set(GRANTED_SCOPES_KEY, it) }
        accessToken = response.accessToken
        expiresAt = clock.now() + response.expiresInSeconds.seconds
        return response.accessToken.right()
    }

    private suspend fun authorizeInteractively(clientId: GoogleOAuthClientId, scopes: Set<String>): Either<CloudError, GoogleTokenResponse> {
        val codeVerifier = base64Url(secureRandomBytes(32))
        val codeChallenge = base64Url(sha256(codeVerifier.encodeToByteArray()))
        val state = base64Url(secureRandomBytes(16))
        val callback = requestAuthorization { redirectUri ->
            URLBuilder(AUTH_URL).apply {
                parameters.append("client_id", clientId.id)
                parameters.append("redirect_uri", redirectUri)
                parameters.append("response_type", "code")
                parameters.append("scope", scopes.joinToString(" "))
                parameters.append("include_granted_scopes", "true")
                parameters.append("code_challenge", codeChallenge)
                parameters.append("code_challenge_method", "S256")
                parameters.append("state", state)
            }.buildString()
        }.getOrElse { return it.left() }

        val parameters = callback.parameters
        if (parameters["state"] != state) return CloudError.Unknown("Invalid authorization response").left()
        parameters["error"]?.let { error ->
            return if (error == "access_denied") CloudError.Cancelled().left()
            else CloudError.Unknown("Google authorization failed: $error").left()
        }
        val code = parameters["code"] ?: return CloudError.Unknown("Google gave no authorization code").left()
        return oAuthClient.exchangeCode(clientId, code, codeVerifier, callback.redirectUri)
    }

    private companion object {
        const val AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
        const val REFRESH_TOKEN_KEY = "refresh_token"
        // space separated, as Google gives them
        const val GRANTED_SCOPES_KEY = "granted_scopes"
        val EXPIRY_MARGIN = 60.seconds

        fun base64Url(bytes: ByteArray) = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(bytes)
    }
}
