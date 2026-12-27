package com.tambapps.pokemon.alakastats.infrastructure.showdown

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.tambapps.pokemon.alakastats.domain.model.Format
import io.ktor.http.decodeURLQueryComponent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * A message the Showdown server sent: the lines of one of its rooms
 * @param roomId the room it's about, empty for the global one (e.g. the login)
 */
data class ShowdownMessage(val roomId: String, val lines: List<String>)

/**
 * The user Showdown says the connection is
 * @param isNamed false for a guest, true once logged in with a name
 * @param allowsLadderBots whether the ladder's search may match the user with a bot (`/allowbots`, `/blockbots`): no
 * for each new connection
 */
data class ShowdownUser(val name: String, val isNamed: Boolean, val allowsLadderBots: Boolean = false)

/**
 * Parses what Showdown sends in a websocket frame: an optional `>roomid` line, then the room's lines
 */
fun parseShowdownMessage(data: String): ShowdownMessage {
    val hasRoom = data.startsWith('>')
    val roomId = if (hasRoom) data.substringBefore('\n').drop(1).trim() else ""
    val body = if (hasRoom) data.substringAfter('\n', "") else data
    return ShowdownMessage(roomId, body.split('\n').filter { it.isNotEmpty() })
}

/**
 * The user of an `|updateuser|USER|NAMED|AVATAR|SETTINGS` line, null for another line. USER starts with the user's
 * rank, a space for most of them. SETTINGS is JSON, e.g. `{"allowLadderBots":true,…}`
 */
fun parseUpdateUser(line: String): ShowdownUser? {
    if (!line.startsWith("|updateuser|")) return null
    val parts = line.split('|')
    val user = parts.getOrNull(2)?.trim() ?: return null
    val name = if (user.firstOrNull()?.isLetterOrDigit() == false) user.drop(1).trim() else user
    val settings = runCatching { Json.parseToJsonElement(parts.drop(5).joinToString("|")) }.getOrNull() as? JsonObject
    val allowsLadderBots = (settings?.get("allowLadderBots") as? JsonPrimitive)?.booleanOrNull == true
    return ShowdownUser(name, parts.getOrNull(3) == "1", allowsLadderBots)
}

/**
 * The id Showdown gives a name: lowercase, letters and digits only
 */
fun showdownId(name: String): String = name.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

/**
 * The matches the user looks for and plays, as Showdown's `|updatesearch|` says
 * @param searching the ids of the formats searched
 * @param games the battles being played, by room id, with their title
 */
data class ShowdownSearch(val searching: List<String> = emptyList(), val games: Map<String, String> = emptyMap()) {
    val isSearching get() = searching.isNotEmpty()

    companion object {
        val NONE = ShowdownSearch()
    }
}

/**
 * The search of an `|updatesearch|JSON` line, null for another line, e.g.
 * `|updatesearch|{"searching":["gen9vgc2026regi"],"games":null}`
 */
fun parseUpdateSearch(line: String): ShowdownSearch? {
    if (!line.startsWith("|updatesearch|")) return null
    val search = runCatching { Json.parseToJsonElement(line.removePrefix("|updatesearch|")) }.getOrNull() as? JsonObject
        ?: return null
    val searching = (search["searching"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    val games = (search["games"] as? JsonObject).orEmpty().mapValues { (_, title) -> (title as? JsonPrimitive)?.contentOrNull.orEmpty() }
    return ShowdownSearch(searching, games)
}

/**
 * The text of a `|popup|MESSAGE` line, how Showdown tells e.g. why it rejected a team, null for another line. `||`
 * are line breaks, and a `|html|` popup loses its tags
 */
fun parsePopup(line: String): String? {
    if (!line.startsWith("|popup|")) return null
    val message = line.removePrefix("|popup|")
    val text = if (message.startsWith("|html|")) {
        message.removePrefix("|html|").replace(HTML_LINE_BREAK, "\n").replace(HTML_TAG, "")
    } else message.replace("||", "\n")
    return text.trim().ifEmpty { null }
}

/**
 * What Showdown answers to `/savereplay`, in a popup of the global room (server/rooms.ts `uploadReplay`): the replay's
 * link, or why it couldn't be saved
 */
sealed interface ShowdownReplayUpload {
    data class Saved(val url: String) : ShowdownReplayUpload
    data class Failed(val message: String) : ShowdownReplayUpload
}

/**
 * The answer to `/savereplay` of a `|popup|` line, null for another line. Saved, it's
 * `|popup||html|<p>Your replay has been uploaded! It's available at:</p><p> <a … href="URL" …>URL</a> <copytext …>`
 */
fun parseReplayUpload(line: String): ShowdownReplayUpload? {
    if (!line.startsWith("|popup|")) return null
    val message = line.removePrefix("|popup|")
    return when {
        message.startsWith("|html|") && REPLAY_UPLOADED in message -> {
            val url = REPLAY_LINK.find(message)?.value
            // the login server gave no id
            if (url == null || url.endsWith("/undefined")) ShowdownReplayUpload.Failed("Showdown didn't give the replay's link")
            else ShowdownReplayUpload.Saved(url)
        }
        message.startsWith(REPLAY_NOT_SAVED) -> ShowdownReplayUpload.Failed(
            "Showdown couldn't save the replay: ${message.removePrefix(REPLAY_NOT_SAVED).replace("||", "\n").trim()}"
        )
        else -> null
    }
}

/**
 * Whether the replay's link is the one of the battle's room: the room's id without `battle-`, and the password of a
 * hidden replay after it (`-PASSWORDpw`), which a private room's id may have too
 */
fun isReplayOfRoom(replayUrl: String, roomId: String): Boolean {
    val replayId = replayUrl.substringBefore('?').substringAfterLast('/')
    val battleId = publicRoomId(roomId).removePrefix("battle-")
    return replayId == battleId || replayId.startsWith("$battleId-") && replayId.endsWith("pw")
}

/** Whether a battle's room is private: its id then ends with a password, `-PASSWORDpw` */
fun isPrivateRoomId(roomId: String): Boolean = roomId.endsWith("pw")

/** The id of a battle's room without the password it has when it's private */
fun publicRoomId(roomId: String): String = if (isPrivateRoomId(roomId)) roomId.substringBeforeLast('-') else roomId

/**
 * The format of a battle, from its room (`battle-FORMAT-NUMBER`, then its password when it's private, which it is from
 * the start when a player asked for it), [Format.NONE] when the app doesn't know it
 */
fun formatOfRoom(roomId: String): Format = publicRoomId(roomId).removePrefix("battle-").substringBeforeLast('-').let { id ->
    Format.entries.find { it.showdownId == id || it.showdownBo3Id == id }
} ?: Format.NONE

/**
 * The new id of a room Showdown renamed, from its `|noinit|rename|NEWID|TITLE` line, which it sends to the old one:
 * a battle's room when a player makes it private or public, or when it ends with its replay hidden. Null when the
 * message isn't one
 */
fun parseRoomRename(message: ShowdownMessage): String? = message.lines.firstOrNull { it.startsWith("|noinit|rename|") }
    ?.split('|')?.getOrNull(3)?.ifBlank { null }

/** Whether Showdown refuses to join the room: it no longer exists, or isn't open to the user */
fun isJoinRefused(message: ShowdownMessage): Boolean =
    message.roomId.isNotEmpty() && message.lines.any { it.startsWith("|noinit|") } && parseRoomRename(message) == null

/**
 * The rooms Showdown renamed: the app keeps calling a room by its first id, which its screens and replays know it by,
 * and Showdown is spoken to with the current one
 * @param currentIds Showdown's current id of each room renamed, by the app's
 */
data class RenamedRooms(private val currentIds: Map<String, String> = emptyMap()) {

    /** Showdown's id of a room of the app */
    fun showdownId(roomId: String): String = currentIds[roomId] ?: roomId

    /** The app's id of a room of Showdown */
    fun appId(showdownId: String): String = currentIds.entries.find { it.value == showdownId }?.key ?: showdownId

    /** With a room of the app having a new id on Showdown */
    fun rename(roomId: String, newId: String): RenamedRooms =
        RenamedRooms(if (newId == roomId) currentIds - roomId else currentIds + (roomId to newId))
}

/**
 * A game of a best-of set
 * @param setRoomId the set's room without its password, if any, the same for all its games
 * @param number from 1
 */
data class BestOfGame(val setRoomId: String, val number: Int)

/**
 * The game of a best-of set a battle is, from its lines: its `|uhtml|bestof|` (or `|uhtmlchange|bestof|`) line
 * `<h2><strong>Game N</strong> of <a href="/SETROOM">a best-of-3</a></h2>` (server/room-battle-bestof.ts). Null for a
 * battle that's not in a set
 */
fun parseBestOfGame(lines: List<String>): BestOfGame? = lines.lastOrNull { it.startsWith("|uhtml|bestof|") || it.startsWith("|uhtmlchange|bestof|") }
    ?.let(BEST_OF_GAME::find)
    ?.let { match -> BestOfGame(publicRoomId(match.groupValues[2]), match.groupValues[1].toInt()) }

private val BEST_OF_GAME = Regex("Game (\\d+)</strong> of <a href=\"/([^\"]+)\"")

private const val REPLAY_UPLOADED = "Your replay has been uploaded"
private const val REPLAY_NOT_SAVED = "Your replay could not be saved:"
private val REPLAY_LINK = Regex("https://replay\\.pokemonshowdown\\.com/[^\"'\\s<>]+")

private val HTML_LINE_BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val HTML_TAG = Regex("<[^>]*>")

/** Whether the lines of a room are the start of a battle: Showdown joins the player to its room with `|init|battle` */
fun isBattleInit(message: ShowdownMessage) = message.roomId.isNotEmpty() && message.lines.any { it == "|init|battle" }

/**
 * Whether the lines of a room are the start of a best-of set: a battle room too, whose games have their own rooms.
 * Its title is the players' names as its games' are: its id tells it apart, `game-bestof3-<format>-<n>` where the
 * games' are `battle-<format>-<n>` (server/rooms.ts, createBattle)
 */
fun isBestOfSetInit(message: ShowdownMessage) = isBattleInit(message) && message.roomId.startsWith(BEST_OF_ROOM_PREFIX)

private const val BEST_OF_ROOM_PREFIX = "game-bestof"

/** Whether the lines of a room say the user left it */
fun isRoomDeinit(message: ShowdownMessage) = message.roomId.isNotEmpty() && message.lines.any { it == "|deinit|" }

/**
 * What Showdown's login server answers to `/api/login`: `]` against JSON hijacking, then JSON with the assertion to send
 * Showdown, or an `actionerror`
 * @return the assertion, or why the login failed
 */
fun parseLoginResponse(body: String): Either<String, String> {
    val response = parseLoginServerJson(body) ?: return "Showdown's login server didn't answer".left()
    (response["actionerror"] as? JsonPrimitive)?.contentOrNull?.let { return it.left() }
    val assertion = (response["assertion"] as? JsonPrimitive)?.takeIf { it.isString }?.content
    return assertion?.right() ?: "Wrong name or password".left()
}

/**
 * What Showdown's login server answers to `/api/upkeep`: the account its session is, and the assertion of the challenge
 * @param username null when the session is no longer valid
 */
data class ShowdownUpkeep(val username: String?, val assertion: String?)

fun parseUpkeepResponse(body: String): ShowdownUpkeep? {
    val response = parseLoginServerJson(body) ?: return null
    val isLoggedIn = (response["loggedin"] as? JsonPrimitive)?.booleanOrNull == true
    val username = (response["username"] as? JsonPrimitive)?.contentOrNull?.ifBlank { null }
    val assertion = (response["assertion"] as? JsonPrimitive)?.contentOrNull?.ifBlank { null }
    return if (isLoggedIn && username != null) ShowdownUpkeep(username, assertion) else ShowdownUpkeep(null, null)
}

private fun parseLoginServerJson(body: String): JsonObject? =
    runCatching { Json.parseToJsonElement(body.trim().removePrefix("]")) }.getOrNull() as? JsonObject

/**
 * The session Showdown's login server keeps in its `sid` cookie, decoded (`NAME,SESSION,HASH`), from the `Set-Cookie`
 * headers of its answer to a login. Null when there's none, or when it's the cookie deleting it
 */
fun parseSidCookie(setCookieHeaders: List<String>): String? = setCookieHeaders.firstNotNullOfOrNull { header ->
    SID_COOKIE.find(header)?.groupValues?.get(1)
        ?.let { runCatching { it.decodeURLQueryComponent(plusIsSpace = false) }.getOrNull() }
        // the deleted cookie is empty, or has no session
        ?.takeIf { sid -> sid.split(',').count { it.isNotEmpty() } == 3 }
}

private val SID_COOKIE = Regex("(?:^|[;,]\\s*)sid=([^;,]*)")
