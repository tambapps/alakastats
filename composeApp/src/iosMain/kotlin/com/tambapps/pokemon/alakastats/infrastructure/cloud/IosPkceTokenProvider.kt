package com.tambapps.pokemon.alakastats.infrastructure.cloud

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.AuthorizationCallback
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.GoogleOAuthClient
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.GoogleOAuthClientId
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.PkceTokenProvider
import io.ktor.http.Url
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.AuthenticationServices.ASWebAuthenticationSessionErrorCodeCanceledLogin
import platform.AuthenticationServices.ASWebAuthenticationSessionErrorDomain
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSBundle
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import platform.UIKit.UIApplication
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import kotlin.coroutines.resume

/**
 * Shows Google's page through ASWebAuthenticationSession, and keeps the refresh token in the Keychain
 */
class IosPkceTokenProvider(
    oAuthClient: GoogleOAuthClient,
    keychain: KeychainStore = KeychainStore("com.tambapps.pokemon.alakastats.googledrive"),
) : PkceTokenProvider(oAuthClient, keychain) {

    // strong references, so that the session isn't collected while it's shown
    private var session: ASWebAuthenticationSession? = null
    private var contextProvider: PresentationContextProvider? = null

    override val clientId: GoogleOAuthClientId?
        get() = (NSBundle.mainBundle.objectForInfoDictionaryKey(CLIENT_ID_INFO_KEY) as? String)
            ?.takeIf { it.isNotBlank() && !it.startsWith("$(") }
            ?.let { GoogleOAuthClientId(it) }

    override suspend fun requestAuthorization(authUrl: (redirectUri: String) -> String): Either<CloudError, AuthorizationCallback> {
        val clientId = clientId ?: return CloudError.Unknown("Google Drive isn't configured in this build").left()
        val scheme = "com.googleusercontent.apps." + clientId.id.removeSuffix(".apps.googleusercontent.com")
        val redirectUri = "$scheme:/oauthredirect"
        return presentSession(authUrl(redirectUri), scheme)
            .map { callbackUrl -> AuthorizationCallback(redirectUri, Url(callbackUrl).parameters) }
    }

    private suspend fun presentSession(authUrl: String, callbackScheme: String): Either<CloudError, String> = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val provider = PresentationContextProvider()
            val session = ASWebAuthenticationSession(
                uRL = NSURL(string = authUrl),
                callbackURLScheme = callbackScheme,
                completionHandler = { url: NSURL?, error: NSError? ->
                    this@IosPkceTokenProvider.session = null
                    contextProvider = null
                    val result = when {
                        url?.absoluteString != null -> url.absoluteString!!.right()
                        error != null && error.domain == ASWebAuthenticationSessionErrorDomain
                                && error.code == ASWebAuthenticationSessionErrorCodeCanceledLogin -> CloudError.Cancelled().left()
                        else -> CloudError.Unknown(error?.localizedDescription ?: "Google authorization failed").left()
                    }
                    if (continuation.isActive) continuation.resume(result)
                }
            )
            session.presentationContextProvider = provider
            session.prefersEphemeralWebBrowserSession = false
            this@IosPkceTokenProvider.session = session
            contextProvider = provider
            continuation.invokeOnCancellation { session.cancel() }
            if (!session.start()) {
                continuation.resume(CloudError.Unknown("Couldn't open Google's sign in page").left())
            }
        }
    }

    private class PresentationContextProvider : NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
        override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): ASPresentationAnchor {
            return UIApplication.sharedApplication.connectedScenes
                .filterIsInstance<UIWindowScene>()
                .flatMap { scene -> scene.windows.filterIsInstance<UIWindow>() }
                .let { windows -> windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull() }
                ?: UIWindow()
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override fun secureRandomBytes(size: Int): ByteArray {
        val bytes = ByteArray(size)
        val status = bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, size.convert(), it.addressOf(0)) }
        check(status == errSecSuccess) { "Couldn't generate random bytes" }
        return bytes
    }

    @OptIn(ExperimentalForeignApi::class, ExperimentalUnsignedTypes::class)
    override fun sha256(input: ByteArray): ByteArray {
        val digest = UByteArray(CC_SHA256_DIGEST_LENGTH)
        input.usePinned { inputPin ->
            digest.usePinned { digestPin ->
                CC_SHA256(inputPin.addressOf(0), input.size.convert(), digestPin.addressOf(0))
            }
        }
        return digest.toByteArray()
    }

    private companion object {
        const val CLIENT_ID_INFO_KEY = "GoogleIosClientId"
    }
}
