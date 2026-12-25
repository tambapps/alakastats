package com.tambapps.pokemon.alakastats.util

/**
 * Inserts the items at the right spot of a chain of battles, in case they were unordered: right after the item whose
 * next reference is theirs, or right before the item they reference as next, or at the end
 */
fun <T> MutableList<T>.insertInChain(items: List<T>, reference: (T) -> String, nextReference: (T) -> String?) {
    for (item in items) {
        val previousIndex = indexOfFirst { isSameBattle(nextReference(it), reference(item)) }
        if (previousIndex >= 0) {
            add(previousIndex + 1, item)
            continue
        }
        val nextIndex = indexOfFirst { isSameBattle(nextReference(item), reference(it)) }
        if (nextIndex >= 0) {
            add(nextIndex, item)
            continue
        }
        add(item)
    }
}

private val REPLAY_PASSWORD = Regex("-[a-z0-9]+pw$")

/**
 * Whether the reference to a next battle is the replay's: a private replay's reference ends with its password
 * (`-PASSWORDpw`), which the previous game, telling the battle's room, doesn't know
 */
fun isSameBattle(nextReference: String?, reference: String) =
    nextReference != null && nextReference.replace(REPLAY_PASSWORD, "") == reference.replace(REPLAY_PASSWORD, "")
