package com.tambapps.pokemon.alakastats.infrastructure.showdown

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
