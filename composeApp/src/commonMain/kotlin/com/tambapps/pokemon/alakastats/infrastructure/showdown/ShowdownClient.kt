package com.tambapps.pokemon.alakastats.infrastructure.showdown

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.tambapps.pokemon.alakastats.PlatformType
import com.tambapps.pokemon.alakastats.infrastructure.security.SecureStore
import com.tambapps.pokemon.alakastats.platform
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.ParametersBuilder
import io.ktor.http.parameters
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

/** Where the connection to Showdown stands */
sealed interface ShowdownStatus {
    data object Disconnected : ShowdownStatus
    /** @param isReconnection whether the connection dropped and is being made again */
    data class Connecting(val isReconnection: Boolean = false) : ShowdownStatus
    /** @param user who Showdown says the connection is: a guest until logged in */
    data class Connected(val user: ShowdownUser) : ShowdownStatus
    data class Failed(val message: String) : ShowdownStatus
}

/**
 * A connection to Pokémon Showdown's main server through its websocket, as its own client does: the app plays on it.
 * It lives on its own, for a battle to go on whatever the screen, and connects again when the connection drops.
 *
 * The account stays logged in between launches without its password, as on Showdown's website: its login server keeps
 * a session, in its `sid` cookie, which the client keeps in the platform's secure storage. With it, `/api/upkeep` gives
 * the assertion of a new connection's challenge
 *
 * On the web the login server answers the app's requests (CORS) only when their form has a `sid`, see [sidField]. The
 * session it opens there is only in a cookie the page can't read: the login lasts until the page is reloaded,
 * the password being kept in memory until then to log in again when the connection drops
 *
 * @param httpClient for the login, which goes through Showdown's login server
 * @param secureStore where the session is kept, none on the web
 */
class ShowdownClient(
    private val httpClient: HttpClient,
    private val secureStore: SecureStore?,
) {

    /** Whether the login lasts between launches: not on the web, where the session can't be read */
    val isSessionKept: Boolean get() = secureStore != null

    // its own client: the app's one has a socket timeout, which would close a quiet connection
    private val socketClient = HttpClient {
        install(WebSockets) {
            // a browser answers the server's pings itself, but can't send its own: Ktor would wait for their pongs,
            // then close the connection
            if (platform.type != PlatformType.Web) pingIntervalMillis = 20.seconds.inWholeMilliseconds
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var connection: Job? = null
    private var session: DefaultClientWebSocketSession? = null

    private val _status = MutableStateFlow<ShowdownStatus>(ShowdownStatus.Disconnected)
    val status: StateFlow<ShowdownStatus> = _status.asStateFlow()

    private val _isRestoringSession = MutableStateFlow(false)
    /** Whether the account kept from a previous launch is being logged in again */
    val isRestoringSession: StateFlow<Boolean> = _isRestoringSession.asStateFlow()

    private val _messages = MutableSharedFlow<ShowdownMessage>(extraBufferCapacity = 256)
    /** What the server sends, as it comes */
    val messages: SharedFlow<ShowdownMessage> = _messages.asSharedFlow()

    private val _search = MutableStateFlow(ShowdownSearch.NONE)
    /** The matches searched and played, as the server last said */
    val search: StateFlow<ShowdownSearch> = _search.asStateFlow()

    private val _battleRooms = MutableStateFlow<List<String>>(emptyList())
    /** The battles' rooms the connection is in, the first one started first */
    val battleRooms: StateFlow<List<String>> = _battleRooms.asStateFlow()

    private val _battleStarts = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** The room of each battle starting */
    val battleStarts: SharedFlow<String> = _battleStarts.asSharedFlow()

    private val _popups = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** What Showdown tells the user, e.g. why it rejected a team */
    val popups: SharedFlow<String> = _popups.asSharedFlow()

    private val _battleLogs = MutableStateFlow<Map<String, ShowdownBattleLog>>(emptyMap())

    // what the login signs, sent by the server once connected
    private val challstr = MutableStateFlow<String?>(null)
    // why Showdown refused the last name asked for
    private val nameError = MutableStateFlow<String?>(null)
    // the battles' rooms of a connection that dropped, to join again
    private var roomsToRejoin = emptySet<String>()
    // the rooms of the best-of sets being played: battle rooms too, holding the set's games, which have their own rooms
    private var bestOfRooms = emptySet<String>()
    // the rooms Showdown renamed since the app knows them
    private val renamedRooms = MutableStateFlow(RenamedRooms())
    // the id of the account the battles are played with: another one, logged in after a reconnection, can't join them
    private var playerId: String? = null
    // what to log in with again after a reconnection when there's no session to do it, only in memory: see [login]
    private var keptLogin: KeptLogin? = null

    private class KeptLogin(val name: String, val password: String)

    private val _lostBattles = MutableStateFlow<Set<String>>(emptySet())
    /** The battles left by a dropped connection that can't be joined again: they ended and Showdown closed their room */
    val lostBattles: StateFlow<Set<String>> = _lostBattles.asStateFlow()

    /**
     * Connects as a guest, unless already connected or connecting, then logs in the account kept from a previous
     * launch, if any. Connects again when the connection drops, a few times
     */
    fun connect() {
        if (connection?.isActive == true) return
        connection = scope.launch {
            var failedAttempts = 0
            var isReconnection = false
            while (true) {
                _status.value = ShowdownStatus.Connecting(isReconnection)
                isReconnection = true
                _isRestoringSession.value = savedSession() != null || keptLogin != null
                val error = runConnection()
                _isRestoringSession.value = false
                // a connection that worked starts the attempts over
                if (error == null) failedAttempts = 0 else failedAttempts++
                val retryDelay = RETRY_DELAYS.getOrNull(failedAttempts)
                if (retryDelay == null) {
                    _status.value = ShowdownStatus.Failed("Couldn't reach Showdown: ${error ?: "the connection dropped"}")
                    break
                }
                _status.value = ShowdownStatus.Connecting(isReconnection = true)
                delay(retryDelay)
            }
        }
    }

    /** @return why the connection couldn't be made, null when it was made and then dropped */
    private suspend fun runConnection(): String? {
        challstr.value = null
        _search.value = ShowdownSearch.NONE
        // a new connection is in no room
        roomsToRejoin = roomsToRejoin + _battleRooms.value + bestOfRooms
        _battleRooms.value = emptyList()
        bestOfRooms = emptySet()
        var wasConnected = false
        return try {
            socketClient.webSocket(SERVER_URL) {
                session = this
                for (frame in incoming) {
                    if (frame is Frame.Text) {
                        wasConnected = true
                        handle(parseShowdownMessage(frame.readText()))
                    }
                }
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (wasConnected) null else e.message ?: e::class.simpleName
        } finally {
            session = null
        }
    }

    /** Leaves Showdown, its battles included */
    fun disconnect() {
        connection?.cancel()
        connection = null
        session = null
        challstr.value = null
        _search.value = ShowdownSearch.NONE
        _battleRooms.value = emptyList()
        _battleLogs.value = emptyMap()
        roomsToRejoin = emptySet()
        bestOfRooms = emptySet()
        renamedRooms.value = RenamedRooms()
        _lostBattles.value = emptySet()
        playerId = null
        keptLogin = null
        _isRestoringSession.value = false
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
            current.send(Frame.Text("${renamedRooms.value.showdownId(roomId)}|$text"))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Looks for a match of the format with the team
     * @param packedTeam the team in Showdown's packed format, see [toShowdownPackedTeam]
     * @param allowBots whether the ladder may match the user with a bot, set with `/allowbots` or `/blockbots` when
     * Showdown's setting differs (it refuses to set it to what it already is)
     * @return false when not connected
     */
    suspend fun search(formatId: String, packedTeam: String, teamId: Uuid?, allowBots: Boolean): Boolean {
        searchedTeam = packedTeam
        searchedTeamId = teamId
        ownSearch.onSearched()
        val allowsBots = (status.value as? ShowdownStatus.Connected)?.user?.allowsLadderBots == true
        val botsCommand = when {
            allowBots == allowsBots -> null
            allowBots -> "/allowbots"
            else -> "/blockbots"
        }
        return (botsCommand == null || send("", botsCommand)) && send("", "/utm $packedTeam") && send("", "/search $formatId")
    }

    // the team, packed, and the app's team last searched with, given to the battles starting
    private var searchedTeam: String? = null
    private var searchedTeamId: Uuid? = null
    // the teams each battle started with, by room: another match may be searched with another team while it goes on.
    // Not kept between launches
    private var battleTeams = emptyMap<String, String>()
    private var battleTeamIds = emptyMap<String, Uuid>()

    /** The team, packed, the battle is played with, whose sheet its screen shows. Null when unknown, as [teamIdOf] */
    fun packedTeamOf(roomId: String): String? = battleTeams[roomId]

    /**
     * The app's team the battle was played with, the one searched with when it started (the games of a best-of set
     * included), null when unknown: a battle rejoined after the app restarted, or not started from a search
     */
    fun teamIdOf(roomId: String): Uuid? = battleTeamIds[roomId]

    private val _replayUploads = MutableSharedFlow<ShowdownReplayUpload>(extraBufferCapacity = 16)

    /**
     * Saves the battle's replay on Showdown, as its client's "Upload and share replay" does. Saving it again, e.g.
     * once more of the battle was played, updates it
     * @param isPrivate whether the replay isn't listed on Showdown, only opened with its link, which has a password.
     * Showdown tells it in the battle's room. Once private, a battle's replay stays so
     * @return the replay's link, or why it couldn't be saved
     */
    suspend fun saveReplay(roomId: String, isPrivate: Boolean): Either<String, String> = coroutineScope {
        // Showdown answers in a popup of the global room, which doesn't say its battle: listened to before sending
        val answer = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(REPLAY_UPLOAD_TIMEOUT) {
                _replayUploads.first { it !is ShowdownReplayUpload.Saved || isReplayOfRoom(it.url, roomId) }
            }
        }
        // a battle ending with its replay hidden by the opponent has its room renamed just after: Showdown got the
        // command for a room that no longer exists
        val resend = launch(start = CoroutineStart.UNDISPATCHED) {
            renamedRooms.map { it.showdownId(roomId) }.distinctUntilChanged().drop(1).collect { send(roomId, "/savereplay") }
        }
        // hidden before it's saved, for it to never be public. A private room's replay is hidden already
        val mustHide = isPrivate && !isPrivateRoomId(renamedRooms.value.showdownId(roomId))
        if ((mustHide && !send(roomId, "/hidereplay")) || !send(roomId, "/savereplay")) {
            resend.cancel()
            answer.cancel()
            return@coroutineScope "Not connected to Showdown".left()
        }
        val upload = answer.await()
        resend.cancel()
        when (upload) {
            is ShowdownReplayUpload.Saved -> upload.url.right()
            is ShowdownReplayUpload.Failed -> upload.message.left()
            null -> "Showdown didn't answer".left()
        }
    }

    suspend fun cancelSearch(): Boolean {
        ownSearch.onCancelled()
        return send("", "/cancelsearch")
    }

    private val ownSearch = OwnSearch()
    private val ownBattles = MutableStateFlow<Set<String>>(emptySet())

    /** Cancels the search made from the app, if any: not one made elsewhere, e.g. on Showdown's website */
    suspend fun cancelOwnSearch() {
        if (ownSearch.isGoingOn) cancelSearch()
    }

    /** Whether the battle is a match searched from the app, rather than elsewhere, e.g. on Showdown's website */
    fun isSearchedHere(roomId: String): Boolean = roomId in ownBattles.value

    /**
     * Forfeits the battle, for the opponent not to wait. The room stays, showing the end of the battle until
     * [leaveBattle]
     * @return false when not connected
     */
    suspend fun forfeit(roomId: String): Boolean = send(roomId, "/forfeit")

    /**
     * Forfeits a whole best-of set, from its own room, which ends the game being played too
     * @param setRoomId the set's room without its password, see [BestOfGame]
     * @return false when not connected, or not in the set's room
     */
    suspend fun forfeitSeries(setRoomId: String): Boolean {
        val room = bestOfRooms.find { publicRoomId(it) == setRoomId } ?: return false
        return send(room, "/forfeit")
    }

    /**
     * All the lines the battle's room received, to show the battle from its start whenever the screen opens, null
     * before it received any
     */
    fun battleLog(roomId: String): Flow<ShowdownBattleLog?> = _battleLogs.map { it[roomId] }.distinctUntilChanged()

    /**
     * Makes a choice of the battle, e.g. `move 1 2, switch 3`, see [turnChoice] and [teamChoice]
     * @param rqid the id of the request it answers
     * @return false when not connected
     */
    suspend fun choose(roomId: String, choice: String, rqid: Int?): Boolean = send(roomId, chooseCommand(choice, rqid))

    /** Takes back the choice made, while the opponent hasn't made theirs */
    suspend fun undoChoice(roomId: String): Boolean = send(roomId, "/undo")

    /** Turns the battle's timer on, making a player who takes too long lose, or asks to turn it off */
    suspend fun setTimer(roomId: String, isOn: Boolean): Boolean = send(roomId, "/timer ${if (isOn) "on" else "off"}")

    /** Leaves the battle's room, once it ended or was forfeited, forgetting its lines */
    suspend fun leaveBattle(roomId: String) {
        send(roomId, "/leave")
        // not to join it again if the connection is being made again
        roomsToRejoin = roomsToRejoin - roomId
        _battleRooms.update { it - roomId }
        _battleLogs.update { it - roomId }
        _lostBattles.update { it - roomId }
    }

    /**
     * Logs in with a Showdown account, kept for the next launches, or takes a name no account has when there's no
     * password.
     *
     * Without a session to log in again with (on the web, or for a name without an account), the name and the password
     * are kept in memory, never stored, until the logout or the end of the app: a connection that drops during a battle
     * must log in again on its own, or the player would lose it
     * @return why it failed, if it did
     */
    suspend fun login(name: String, password: String): Either<String, ShowdownUser> = logIn(name, password).onRight {
        // where the session can be kept, the password never is
        keptLogin = if (password.isEmpty() || !isSessionKept) KeptLogin(name, password) else null
    }

    private suspend fun logIn(name: String, password: String): Either<String, ShowdownUser> {
        val id = showdownId(name)
        if (id.isEmpty()) return "Enter your Showdown name".left()
        val challenge = withTimeoutOrNull(15.seconds) { challstr.filterNotNull().first() }
            ?: return "Not connected to Showdown".left()
        val assertion = try {
            if (password.isEmpty()) requestAssertion(id, challenge).right() else requestLogin(name, password, challenge)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return "Couldn't reach Showdown's login server: ${e.message ?: e::class.simpleName}".left()
        }
        return assertion.fold({ it.left() }, { rename(name, it) })
    }

    /**
     * Logs the account out: forgets its session, here and on Showdown's login server, and connects again as a guest
     */
    suspend fun logout() {
        val sid = savedSession()
        secureStore?.delete(SID_KEY)
        val user = (status.value as? ShowdownStatus.Connected)?.user
        if (sid != null) {
            try {
                httpClient.submitForm(
                    "$LOGIN_SERVER_URL/logout",
                    parameters {
                        append("userid", showdownId(user?.name ?: sid.substringBefore(',')))
                        append("sid", sid)
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // the session expires on its own
            }
        }
        disconnect()
        connect()
    }

    // sends Showdown the assertion of the name, then waits for the user or why it refused the name
    private suspend fun rename(name: String, assertion: String): Either<String, ShowdownUser> {
        when {
            // the name has an account: it needs its password
            assertion == ";" -> return "This name is registered: enter its password".left()
            assertion.startsWith(";;") -> return assertion.drop(2).left()
            assertion.isBlank() || assertion.startsWith("<") -> return "Showdown refused the login".left()
        }
        val id = showdownId(name)
        nameError.value = null
        if (!send("", "/trn $name,0,$assertion")) return "Not connected to Showdown".left()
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
                sidField()
            },
        ).bodyAsText().trim()

    // the assertion of an account, or why the login failed. Keeps the session the login server opens
    private suspend fun requestLogin(name: String, password: String, challenge: String): Either<String, String> {
        val response = httpClient.submitForm(
            "$LOGIN_SERVER_URL/login",
            parameters {
                append("name", name)
                append("pass", password)
                append("challstr", challenge)
                sidField()
            },
        )
        val assertion = parseLoginResponse(response.bodyAsText())
        if (assertion.isRight()) {
            parseSidCookie(response.headers.getAll(HttpHeaders.SetCookie).orEmpty())?.let { secureStore?.set(SID_KEY, it) }
        }
        return assertion
    }

    // logs in again after a reconnection with what the user logged in with, when no session is kept
    private fun logInAgain(kept: KeptLogin, challenge: String) {
        _isRestoringSession.value = true
        scope.launch {
            try {
                var error: String? = null
                for (attempt in 1..LOGIN_ATTEMPTS) {
                    // also when Showdown still has the dropped connection under a name without an account
                    if (attempt > 1) delay(LOGIN_RETRY_DELAY)
                    // the connection dropped again, which logs in on its own, or the user logged in or out meanwhile
                    if (challstr.value != challenge || keptLogin !== kept) return@launch
                    error = logIn(kept.name, kept.password).fold({ it }, { null })
                    if (error == null) return@launch
                }
                _popups.tryEmit("Couldn't log in again as ${kept.name}: $error")
            } finally {
                if (challstr.value == challenge) _isRestoringSession.value = false
            }
        }
    }

    // logs in the account of the session kept, as Showdown's website does at each visit
    private fun restoreSession(challenge: String) {
        val sid = savedSession()
        val isGuest = (status.value as? ShowdownStatus.Connected)?.user?.isNamed != true
        val kept = keptLogin
        if (kept != null && isGuest) {
            logInAgain(kept, challenge)
            return
        }
        if (sid == null || !isGuest) {
            _isRestoringSession.value = false
            return
        }
        _isRestoringSession.value = true
        scope.launch {
            try {
                val upkeep = parseUpkeepResponse(
                    httpClient.submitForm(
                        "$LOGIN_SERVER_URL/upkeep",
                        parameters {
                            append("challstr", challenge)
                            append("sid", sid)
                        },
                    ).bodyAsText()
                )
                when {
                    upkeep == null -> Unit
                    // the session expired, or was logged out elsewhere
                    upkeep.username == null -> secureStore?.delete(SID_KEY)
                    upkeep.assertion != null -> rename(upkeep.username, upkeep.assertion)
                        .onLeft { _popups.tryEmit("Couldn't log in again as ${upkeep.username}: $it") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // stays a guest, the session is kept for the next connection
            } finally {
                _isRestoringSession.value = false
            }
        }
    }

    private fun savedSession(): String? = secureStore?.get(SID_KEY)

    /**
     * The `sid` of a request needing no session (login, assertion of a name no account has): a placeholder, which the
     * login server ignores. Its form having a `sid` is what makes the server answer the web app (CORS), which it does
     * for no other: its cookies, sent by a browser, are its only CSRF risk, and a `sid` field means none were sent.
     * The requests stay CORS "simple" (a form POST, no custom header, no credentials), or the browser would first ask
     * with an OPTIONS, which the server doesn't answer for CORS. The requests with the session kept (upkeep, logout)
     * send it, and only happen in the apps
     */
    private fun ParametersBuilder.sidField() = append("sid", PLACEHOLDER_SID)

    /**
     * The app's id of a room of Showdown. A battle left by a dropped connection may have been renamed meanwhile, made
     * private or public: it's known by its id without its password
     */
    private fun appRoomId(showdownRoomId: String): String {
        val roomId = renamedRooms.value.appId(showdownRoomId)
        if (roomId in roomsToRejoin || roomId in _battleRooms.value) return roomId
        val rejoined = roomsToRejoin.find { publicRoomId(it) == publicRoomId(roomId) } ?: return roomId
        renamedRooms.update { it.rename(rejoined, showdownRoomId) }
        return rejoined
    }

    private fun handle(received: ShowdownMessage) {
        val message = if (received.roomId.isEmpty()) received else received.copy(roomId = appRoomId(received.roomId))
        val newRoomId = parseRoomRename(message)
        if (newRoomId != null) {
            renamedRooms.update { it.rename(message.roomId, newRoomId) }
            return
        }
        if (isJoinRefused(message)) {
            if (message.roomId in roomsToRejoin) {
                roomsToRejoin = roomsToRejoin - message.roomId
                _lostBattles.update { it + message.roomId }
            }
            return
        }
        if (message.roomId.isEmpty()) {
            for (line in message.lines) {
                when {
                    line.startsWith("|challstr|") -> line.removePrefix("|challstr|").let {
                        challstr.value = it
                        restoreSession(it)
                    }
                    line.startsWith("|nametaken|") -> nameError.value =
                        line.split('|').getOrNull(3)?.ifBlank { null } ?: "Showdown refused this name"
                    line.startsWith("|updatesearch|") -> parseUpdateSearch(line)?.let(::updateSearch)
                    else -> parseUpdateUser(line)?.let {
                        _status.value = ShowdownStatus.Connected(it)
                        if (it.isNamed) onLoggedIn(showdownId(it.name))
                    }
                }
            }
        }
        // the answers to /savereplay go to the battle saving it, not to the popups the lobby shows
        message.lines.firstNotNullOfOrNull(::parseReplayUpload)?.let { _replayUploads.tryEmit(it) }
            ?: message.lines.firstNotNullOfOrNull(::parsePopup)?.let { _popups.tryEmit(it) }
        if (isBestOfSetInit(message)) {
            // not a game: the games of the set have their own rooms, which start as battles do
            bestOfRooms = bestOfRooms + message.roomId
            roomsToRejoin = roomsToRejoin - message.roomId
        } else if (isBattleInit(message) && message.roomId !in _battleRooms.value) {
            _battleRooms.update { it + message.roomId }
            // a battle joined again goes on where it's shown
            if (message.roomId in roomsToRejoin) roomsToRejoin = roomsToRejoin - message.roomId
            else {
                searchedTeam?.let { battleTeams = battleTeams + (message.roomId to it) }
                searchedTeamId?.let { battleTeamIds = battleTeamIds + (message.roomId to it) }
                if (ownSearch.onBattleStarted()) ownBattles.update { it + message.roomId }
                _battleStarts.tryEmit(message.roomId)
            }
        } else if (isRoomDeinit(message)) {
            _battleRooms.update { it - message.roomId }
            bestOfRooms = bestOfRooms - message.roomId
        }
        // not the room's end, nor what follows leaving it (e.g. "|l|", the user leaving), which would bring back a log
        // without the battle's start: a battle showing nothing, never ending
        if (message.roomId in _battleRooms.value && !isRoomDeinit(message)) {
            keepBattleLines(message)
        }
        _messages.tryEmit(message)
    }

    private fun keepBattleLines(message: ShowdownMessage) {
        _battleLogs.update { logs ->
            val log = logs[message.roomId]
            val newLog = when {
                // Showdown sends the whole battle when joining its room, again after a reconnection
                isBattleInit(message) -> ShowdownBattleLog((log?.generation ?: 0) + 1, message.lines)
                log == null -> ShowdownBattleLog(0, message.lines)
                else -> log.copy(lines = log.lines + message.lines)
            }
            logs + (message.roomId to newLog)
        }
    }

    // joins again the battles left by a dropped connection. Showdown does it itself for those going on, once logged in:
    // the others ended meanwhile, and are joined for their end and their replay
    private fun onLoggedIn(userId: String) {
        val isSamePlayer = playerId == null || playerId == userId
        playerId = userId
        if (roomsToRejoin.isEmpty()) return
        if (!isSamePlayer) {
            _lostBattles.update { it + roomsToRejoin }
            roomsToRejoin = emptySet()
            return
        }
        val challenge = challstr.value
        scope.launch {
            delay(REJOIN_DELAY)
            // the connection dropped again: joined by the next one
            if (challstr.value != challenge) return@launch
            roomsToRejoin.forEach { send("", "/join ${renamedRooms.value.showdownId(it)}") }
        }
    }

    private fun updateSearch(received: ShowdownSearch) {
        val search = received.copy(games = received.games.mapKeys { appRoomId(it.key) })
        _search.value = search
        // the battles left by a dropped connection, joined again as Showdown's client does. Not a battle starting,
        // which Showdown joins the user to
        val roomsToJoin = search.games.keys.filter { it in roomsToRejoin && it !in _battleRooms.value }
        if (roomsToJoin.isNotEmpty()) scope.launch { roomsToJoin.forEach { send("", "/join ${renamedRooms.value.showdownId(it)}") } }
    }

    companion object {
        /** The websocket of Showdown's main server, the one its client plays on */
        const val SERVER_URL = "wss://sim3.psim.us/showdown/websocket"
        const val LOGIN_SERVER_URL = "https://play.pokemonshowdown.com/api"
        private const val SID_KEY = "showdown_sid"
        private const val PLACEHOLDER_SID = "x"
        /** How long to wait before connecting again, after each failed attempt in a row */
        private val RETRY_DELAYS: List<Duration> = listOf(1.seconds, 3.seconds, 5.seconds, 10.seconds, 20.seconds, 30.seconds)
        private val REPLAY_UPLOAD_TIMEOUT = 30.seconds
        private const val LOGIN_ATTEMPTS = 3
        private val LOGIN_RETRY_DELAY = 3.seconds
        /** How long Showdown has, once logged in, to join the user again to the battles going on */
        private val REJOIN_DELAY = 2.seconds
    }
}
