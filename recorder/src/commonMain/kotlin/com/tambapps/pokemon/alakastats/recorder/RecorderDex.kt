package com.tambapps.pokemon.alakastats.recorder

import kotlinx.serialization.Serializable

/**
 * The names of the game, in the language of the videos, to recognize what is read on them, and what tells a Pokémon
 * shown under a nickname: the moves it can learn, its abilities and its Mega Stone
 *
 * @param learnsets the ids of the moves each species can learn, by its id
 * @param speciesAbilities the ids of the abilities each species can have, by its id
 * @param speciesTypes the types each species has, one or two, by its id, e.g. FIRE and FLYING
 * @param megaStones the id of the species each Mega Stone mega evolves, by the id of the stone, e.g. charizard for
 * charizardite-y
 * @param foreignSpecies the names of the species in another language: the game shows the Pokémon of a player whose game
 * is in it so, e.g. Primarina for Oratoria
 */
class RecorderDex(
    species: List<Named>,
    items: List<Named>,
    abilities: List<Named>,
    moves: List<Named>,
    val learnsets: Map<String, Set<String>> = emptyMap(),
    val speciesAbilities: Map<String, Set<String>> = emptyMap(),
    val megaStones: Map<String, String> = emptyMap(),
    foreignSpecies: List<Named> = emptyList(),
    private val speciesTypes: Map<String, List<String>> = emptyMap(),
) {
    /** [name] is the one shown by the game, e.g. Drattak in French. The megas aren't needed: messages announce them */
    @Serializable
    data class Named(val id: String, val name: String)

    class Entry internal constructor(val id: String, val name: String) {
        internal val folded = fold(name)
    }

    val species = species.map { Entry(it.id, it.name) }
    val items = items.map { Entry(it.id, it.name) }
    val abilities = abilities.map { Entry(it.id, it.name) }
    val moves = moves.map { Entry(it.id, it.name) }

    private val foreignSpecies = foreignSpecies.map { Entry(it.id, it.name) }

    fun species(text: String, minScore: Double = 0.8) = best(text, species, minScore)

    /** the species whose name in another language is the text: the entry in the language of the videos */
    fun foreignSpecies(text: String, minScore: Double = 0.9) =
        best(text, foreignSpecies, minScore)?.let { found -> species.firstOrNull { it.id == found.id } }

    /** the ids of the species having the types: one or two, each being one of a few types */
    fun speciesOfTypes(types: List<Set<String>>): Set<String> = speciesTypes.filterValues { own ->
        own.size == types.size && (own.indices.all { own[it] in types[it] } || own.indices.all { own[it] in types[own.size - 1 - it] })
    }.keys

    fun item(text: String, minScore: Double = 0.8) = best(text, items, minScore)
    fun ability(text: String, minScore: Double = 0.8) = best(text, abilities, minScore)
    fun move(text: String, minScore: Double = 0.8) = best(text, moves, minScore)

    private fun best(text: String, entries: List<Entry>, minScore: Double): Entry? {
        val target = fold(text)
        if (target.length < 3) return null
        var bestEntry: Entry? = null
        var bestScore = minScore
        for (entry in entries) {
            if (entry.folded == target) return entry
            val score = similarity(entry.folded, target)
            if (score >= bestScore) {
                bestScore = score
                bestEntry = entry
            }
        }
        return bestEntry
    }
}

private val accents = mapOf(
    'à' to "a", 'â' to "a", 'ä' to "a", 'á' to "a", 'ã' to "a", 'å' to "a",
    'ç' to "c",
    'é' to "e", 'è' to "e", 'ê' to "e", 'ë' to "e",
    'î' to "i", 'ï' to "i", 'í' to "i", 'ì' to "i",
    'ô' to "o", 'ö' to "o", 'ó' to "o", 'ò' to "o", 'õ' to "o",
    'ù' to "u", 'û' to "u", 'ü' to "u", 'ú' to "u",
    'ÿ' to "y", 'ý' to "y",
    'ñ' to "n", 'œ' to "oe", 'æ' to "ae",
    '’' to "'", '‘' to "'",
)

/** lowercase, no accents, straight apostrophes, single spaces */
internal fun fold(text: String): String = buildString {
    for (char in text.lowercase()) append(accents[char] ?: char)
}.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

/** 1 - the Levenshtein distance over the length of the longest */
internal fun similarity(a: String, b: String): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    var previous = IntArray(b.length + 1) { it }
    var current = IntArray(b.length + 1)
    for (i in 1..a.length) {
        current[0] = i
        for (j in 1..b.length) {
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        }
        val swap = previous
        previous = current
        current = swap
    }
    return 1 - previous[b.length].toDouble() / maxOf(a.length, b.length)
}
