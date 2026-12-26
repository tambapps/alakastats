package com.tambapps.pokemon.alakastats.infrastructure.cloud

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.GoogleOAuthClient
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.GoogleOAuthClientId
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.PRIVATE_SYNC_SCOPES
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.SHARING_SCOPES
import com.tambapps.pokemon.alakastats.infrastructure.security.SecureStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.Parameters
import io.ktor.http.Url
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class BrowserPkceTokenProviderTest {

    private class MemoryStore : SecureStore {
        val values = mutableMapOf<String, String>()
        override fun get(key: String) = values[key]
        override fun set(key: String, value: String) {
            values[key] = value
        }
        override fun delete(key: String) {
            values.remove(key)
        }
    }

    private val store = MemoryStore()
    private val tokenRequests = mutableListOf<Parameters>()
    private val pagesOpened = mutableListOf<Url>()

    private val oAuthClient = GoogleOAuthClient(HttpClient(MockEngine { request ->
        tokenRequests += (request.body as FormDataContent).formData
        respond("""{"access_token":"access-${tokenRequests.size}","refresh_token":"refresh","scope":"${SHARING_SCOPES.joinToString(" ")}"}""")
    }), Json { ignoreUnknownKeys = true })

    /** @param answer the query Google redirects to the app with, from the state it was given. None if null */
    private fun provider(timeout: Duration = 1.minutes, answer: (state: String) -> String?) = BrowserPkceTokenProvider(
        oAuthClient, store, GoogleOAuthClientId("client", "secret"),
        openBrowser = { url ->
            val page = Url(url)
            pagesOpened += page
            answer(page.parameters["state"]!!)?.let { query ->
                thread {
                    val redirectUri = page.parameters["redirect_uri"]
                    assertEquals(404, get("$redirectUri/favicon.ico"))
                    get("$redirectUri/?$query")
                }
            }
        },
        bringAppToFront = {},
        timeout = timeout,
    )

    private fun get(url: String) = (URI(url).toURL().openConnection() as HttpURLConnection).responseCode

    @Test
    fun signsInThroughTheBrowserThenRefreshesTheToken() = runBlocking {
        assertEquals("access-1".right(), provider { "code=a%2Fcode&state=$it" }.accessToken(interactive = true, PRIVATE_SYNC_SCOPES))
        val page = pagesOpened.single().parameters
        val exchange = tokenRequests.single()
        assertEquals("a/code", exchange["code"])
        assertEquals("client", exchange["client_id"])
        assertEquals("secret", exchange["client_secret"])
        assertEquals(page["redirect_uri"], exchange["redirect_uri"])
        assertTrue(page["redirect_uri"]!!.startsWith("http://127.0.0.1:"))
        val challenge = MessageDigest.getInstance("SHA-256").digest(exchange["code_verifier"]!!.toByteArray())
        assertEquals(Base64.getUrlEncoder().withoutPadding().encodeToString(challenge), page["code_challenge"])

        // at the next launch: no browser
        assertEquals("access-2".right(), provider { null }.accessToken(interactive = false, SHARING_SCOPES))
        assertEquals("refresh_token", tokenRequests.last()["grant_type"])
        assertEquals("refresh", tokenRequests.last()["refresh_token"])
        assertEquals(1, pagesOpened.size)
    }

    @Test
    fun refusedByTheUser() = runBlocking {
        assertEquals(CloudError.Cancelled().left(), provider { "error=access_denied&state=$it" }.accessToken(interactive = true))
        assertTrue(tokenRequests.isEmpty())
    }

    @Test
    fun ignoresACodeItDidNotAskFor() = runBlocking {
        val result = provider { "code=code&state=other" }.accessToken(interactive = true)
        assertIs<CloudError.Unknown>(assertIs<Either.Left<CloudError>>(result).value)
        assertTrue(tokenRequests.isEmpty())
    }

    @Test
    fun givesUpWhenThePageIsClosed() = runBlocking {
        assertEquals(CloudError.Cancelled().left(), provider(timeout = 200.milliseconds) { null }.accessToken(interactive = true))
    }

    @Test
    fun opensNothingWhenNotInteractive() = runBlocking {
        assertEquals(CloudError.NeedsUserInteraction().left(), provider { null }.accessToken(interactive = false))
        assertTrue(pagesOpened.isEmpty())
    }

    @Test
    fun forgetsTheTokensWhenSigningOut() = runBlocking {
        val provider = provider { "code=code&state=$it" }
        provider.accessToken(interactive = true)
        provider.signOut()
        assertNull(store.values["refresh_token"])
        assertEquals("refresh", tokenRequests.last()["token"])
    }
}
