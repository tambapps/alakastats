package com.tambapps.pokemon.alakastats.infrastructure.showdown

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.parameters
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.seconds

/** Where the connection to Showdown stands */
sealed interface ShowdownStatus {
    data object Disconnected : ShowdownStatus
    data object Connecting : ShowdownStatus
    /** @param user who Showdown says the connection is: a guest until logged in */
    data class Connected(val user: ShowdownUser) : ShowdownStatus
    data class Failed(val message: String) : ShowdownStatus
}

/**
 * A connection to Pokémon Showdown's main server through its websocket, as its own client does: the app plays on it.
 * It lives on its own, for a battle to go on whatever the screen
 * @param httpClient for the login, which goes through Showdown's login server
 */
class ShowdownClient(private val httpClient: HttpClient, private val json: Json) {

    // its own client: the app's one has a socket timeout, which would close a quiet connection
    private val socketClient = HttpClient {
        install(WebSockets) {
            pingIntervalMillis = 20.seconds.inWholeMilliseconds
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var connection: Job? = null
    private var session: DefaultClientWebSocketSession? = null

    private val _status = MutableStateFlow<ShowdownStatus>(ShowdownStatus.Disconnected)
    val status: StateFlow<ShowdownStatus> = _status.asStateFlow()

    private val _messages = MutableSharedFlow<ShowdownMessage>(extraBufferCapacity = 256)
    /** What the server sends, as it comes */
    val messages: SharedFlow<ShowdownMessage> = _messages.asSharedFlow()

    // what the login signs, sent by the server once connected
    private val challstr = MutableStateFlow<String?>(null)
    // why Showdown refused the last name asked for
    private val nameError = MutableStateFlow<String?>(null)

    /** Connects as a guest, unless already connected or connecting */
    fun connect() {
        if (connection?.isActive == true) return
        _status.value = ShowdownStatus.Connecting
        challstr.value = null
        connection = scope.launch {
            try {
                socketClient.webSocket(SERVER_URL) {
                    session = this
                    for (frame in incoming) {
                        if (frame is Frame.Text) handle(parseShowdownMessage(frame.readText()))
                    }
                }
                _status.value = ShowdownStatus.Disconnected
            } catch (e: CancellationException) {
                _status.value = ShowdownStatus.Disconnected
                throw e
            } catch (e: Exception) {
                _status.value = ShowdownStatus.Failed("Couldn't reach Showdown: ${e.message ?: e::class.simpleName}")
            } finally {
                session = null
            }
        }
    }

    fun disconnect() {
        connection?.cancel()
        connection = null
        session = null
        challstr.value = null
        _status.value = ShowdownStatus.Disconnected
    }

    /**
     * Sends a message to a room, as Showdown's client does: `roomid|text`
     * @param roomId empty for the global room, e.g. for /search
     * @return false when not connected
     */
    suspend fun send(roomId: String, text: String): Boolean {
        val current = session ?: return false
        return try {
            current.send(Frame.Text("$roomId|$text"))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Logs in with a Showdown account, or takes a name no account has when there's no password
     * @return why it failed, if it did
     */
    suspend fun login(name: String, password: String): Either<String, ShowdownUser> {
        val id = showdownId(name)
        if (id.isEmpty()) return "Enter your Showdown name".left()
        val challenge = withTimeoutOrNull(15.seconds) { challstr.filterNotNull().first() }
            ?: return "Not connected to Showdown".left()
        val assertion = try {
            if (password.isEmpty()) requestAssertion(id, challenge) else requestLogin(name, password, challenge)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return "Couldn't reach Showdown's login server: ${e.message ?: e::class.simpleName}".left()
        }
        when {
            assertion == null -> return "Wrong name or password".left()
            // the name has an account: it needs its password
            assertion == ";" -> return "This name is registered: enter its password".left()
            assertion.startsWith(";;") -> return assertion.drop(2).left()
            assertion.isBlank() || assertion.startsWith("<") -> return "Showdown refused the login".left()
        }
        nameError.value = null
        if (!send("", "/trn $name,0,$assertion")) return "Not connected to Showdown".left()
        // Showdown answers with the user, or why it refused the name
        val outcome = withTimeoutOrNull(15.seconds) {
            combine(status, nameError) { status, error ->
                when {
                    error != null -> error.left()
                    status is ShowdownStatus.Connected && status.user.isNamed && showdownId(status.user.name) == id ->
                        status.user.right()
                    else -> null
                }
            }.filterNotNull().first()
        }
        return outcome ?: "Showdown didn't answer the login".left()
    }

    // the assertion of a name no account has, ";" if one has it
    private suspend fun requestAssertion(id: String, challenge: String): String =
        httpClient.submitForm(
            "$LOGIN_SERVER_URL/getassertion",
            parameters {
                append("userid", id)
                append("challstr", challenge)
            },
        ).bodyAsText().trim()

    // the assertion of an account, null when its name or password is wrong
    private suspend fun requestLogin(name: String, password: String, challenge: String): String? {
        val body = httpClient.submitForm(
            "$LOGIN_SERVER_URL/login",
            parameters {
                append("name", name)
                append("pass", password)
                append("challstr", challenge)
            },
        ).bodyAsText()
        // the JSON is prefixed with ] against JSON hijacking
        val response = json.parseToJsonElement(body.trim().removePrefix("]")) as? JsonObject ?: return null
        return response["assertion"]?.jsonPrimitive?.content
    }

    private fun handle(message: ShowdownMessage) {
        if (message.roomId.isEmpty()) {
            for (line in message.lines) {
                when {
                    line.startsWith("|challstr|") -> challstr.value = line.removePrefix("|challstr|")
                    line.startsWith("|nametaken|") -> nameError.value =
                        line.split('|').getOrNull(3)?.ifBlank { null } ?: "Showdown refused this name"
                    else -> parseUpdateUser(line)?.let { _status.value = ShowdownStatus.Connected(it) }
                }
            }
        }
        _messages.tryEmit(message)
    }

    companion object {
        /** The websocket of Showdown's main server, the one its client plays on */
        const val SERVER_URL = "wss://sim3.psim.us/showdown/websocket"
        const val LOGIN_SERVER_URL = "https://play.pokemonshowdown.com/api"
    }
}
