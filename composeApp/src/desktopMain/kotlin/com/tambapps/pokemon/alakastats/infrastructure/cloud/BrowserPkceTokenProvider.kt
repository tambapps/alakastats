package com.tambapps.pokemon.alakastats.infrastructure.cloud

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.AuthorizationCallback
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.GoogleOAuthClient
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.GoogleOAuthClientId
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.PkceTokenProvider
import com.tambapps.pokemon.alakastats.infrastructure.security.SecureStore
import io.ktor.http.Parameters
import io.ktor.http.parseQueryString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Desktop
import java.net.InetSocketAddress
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Shows Google's page in the user's browser, which Google then redirects to a server the app runs on this computer,
 * only for the time of the sign-in
 *
 * @param timeout the browser doesn't tell when the user closes Google's page: given up after it. Leaving the screen
 * asking for the sign-in gives it up too
 */
internal class BrowserPkceTokenProvider(
    oAuthClient: GoogleOAuthClient,
    secureStore: SecureStore,
    override val clientId: GoogleOAuthClientId,
    private val openBrowser: (url: String) -> Unit = { Desktop.getDesktop().browse(URI(it)) },
    private val bringAppToFront: () -> Unit = { Desktop.getDesktop().requestForeground(true) },
    private val timeout: Duration = 5.minutes,
) : PkceTokenProvider(oAuthClient, secureStore) {

    override suspend fun requestAuthorization(
        authUrl: (redirectUri: String) -> String
    ): Either<CloudError, AuthorizationCallback> = withContext(Dispatchers.IO) {
        val answer = CompletableDeferred<Parameters>()
        // any free port, reachable from this computer only
        val server = try {
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        } catch (e: Exception) {
            return@withContext CloudError.Unknown("Couldn't prepare the sign in: ${e.message}", e).left()
        }
        try {
            server.createContext("/") { exchange ->
                val parameters = parseQueryString(exchange.requestURI.rawQuery.orEmpty())
                // the browser also asks for an icon
                val isAnswer = exchange.requestURI.path == "/" && ("code" in parameters || "error" in parameters)
                exchange.respond(if (isAnswer) 200 else 404, if (isAnswer) answerPage(parameters) else "")
                if (isAnswer) answer.complete(parameters)
            }
            server.start()
            val redirectUri = "http://127.0.0.1:${server.address.port}"
            try {
                openBrowser(authUrl(redirectUri))
            } catch (e: Exception) {
                return@withContext CloudError.Unknown("Couldn't open your browser: ${e.message}", e).left()
            }
            val parameters = withTimeoutOrNull(timeout) { answer.await() }
                ?: return@withContext CloudError.Cancelled().left()
            // only a comfort
            runCatching(bringAppToFront)
            AuthorizationCallback(redirectUri, parameters).right()
        } finally {
            server.stop(0)
        }
    }

    override fun secureRandomBytes(size: Int) = ByteArray(size).also(SecureRandom()::nextBytes)

    override fun sha256(input: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(input)
}

private fun HttpExchange.respond(status: Int, html: String) = use {
    val body = html.encodeToByteArray()
    responseHeaders.add("Content-Type", "text/html; charset=utf-8")
    sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
    if (body.isNotEmpty()) responseBody.write(body)
}

private fun answerPage(parameters: Parameters): String {
    val text = if ("code" in parameters) "You can close this page and go back to Alakastats."
    else "Google Drive wasn't connected. You can close this page and try again in Alakastats."
    return """
        <!DOCTYPE html>
        <html>
        <head><title>Alakastats</title><meta name="color-scheme" content="light dark"></head>
        <body style="font-family: system-ui; text-align: center; margin-top: 20vh"><h1>Alakastats</h1><p>$text</p></body>
        </html>
    """.trimIndent()
}
