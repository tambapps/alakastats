package com.tambapps.pokemon.alakastats.infrastructure.showdown

import arrow.core.Either
import arrow.core.left
import arrow.core.right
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
 */
data class ShowdownUser(val name: String, val isNamed: Boolean)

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
 * rank, a space for most of them
 */
fun parseUpdateUser(line: String): ShowdownUser? {
    if (!line.startsWith("|updateuser|")) return null
    val parts = line.split('|')
    val user = parts.getOrNull(2)?.trim() ?: return null
    val name = if (user.firstOrNull()?.isLetterOrDigit() == false) user.drop(1).trim() else user
    return ShowdownUser(name, parts.getOrNull(3) == "1")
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

private val HTML_LINE_BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val HTML_TAG = Regex("<[^>]*>")

/** Whether the lines of a room are the start of a battle: Showdown joins the player to its room with `|init|battle` */
fun isBattleInit(message: ShowdownMessage) = message.roomId.isNotEmpty() && message.lines.any { it == "|init|battle" }

/**
 * Whether the lines of a room are the start of a best-of set: a battle room too, whose games have their own rooms. Its
 * title is its format's name and `(Best-of-3)`, a game's the players' names (server/room-battle-bestof.ts)
 */
fun isBestOfSetInit(message: ShowdownMessage) = isBattleInit(message) && message.lines.any { line ->
    line.startsWith("|title|") && BEST_OF_TITLE.containsMatchIn(line)
}

private val BEST_OF_TITLE = Regex("\\(Best-of-\\d+\\)")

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
