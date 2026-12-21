package com.tambapps.pokemon.alakastats.infrastructure.showdown

import com.tambapps.pokemon.Gender
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.pokepaste.parser.PokePaste

/**
 * The team in Showdown's packed format, the one `/utm` takes, as Showdown's `Teams.pack` writes it: one Pokémon per
 * `]`, each one `NICKNAME|SPECIES|ITEM|ABILITY|MOVES|NATURE|EVS|GENDER|IVS|SHINY|LEVEL|HAPPINESS,,,,,TERATYPE`.
 * The species is left empty when it's the nickname, the default values (0 EVs, 31 IVs, level 100, 255 happiness) are
 * left empty too, and the names lose what isn't a letter or a digit, as Showdown reads them by their id
 */
fun PokePaste.toShowdownPackedTeam(): String = pokemons.joinToString("]") { it.toPackedSet() }

private fun Pokemon.toPackedSet(): String {
    val species = name.value
    val nickname = surname?.takeIf { it.isNotBlank() } ?: species
    return listOf(
        // the separators can't be in a nickname
        nickname.replace(PACKED_SEPARATORS, ""),
        if (packName(nickname) == packName(species)) "" else packName(species),
        packName(item?.value.orEmpty()),
        packName(ability?.value.orEmpty()),
        moves.joinToString(",") { packName(it.value) },
        nature?.name?.lowercase()?.replaceFirstChar { it.uppercase() }.orEmpty(),
        packStats(evs) { if (it == 0) "" else it.toString() },
        when (gender) {
            Gender.MALE -> "M"
            Gender.FEMALE -> "F"
            Gender.ASEXUAL, null -> ""
        },
        packStats(ivs) { if (it == 31) "" else it.toString() },
        if (shiny) "S" else "",
        if (level == 100) "" else level.toString(),
        (if (happiness == 255) "" else happiness.toString()) +
            // the hidden power type, the Poké Ball, Gigantamax and the Dynamax level, which the app has none of
            (teraType?.let { ",,,,," + it.name.lowercase().replaceFirstChar { c -> c.uppercase() } } ?: ""),
    ).joinToString("|")
}

/** HP, Atk, Def, SpA, SpD, Spe, nothing at all when they all are the default */
private fun packStats(stats: PokeStats, value: (Int) -> String): String {
    val packed = with(stats) { listOf(hp, attack, defense, specialAttack, specialDefense, speed) }.joinToString(",") { value(it) }
    return if (packed == ",,,,,") "" else packed
}

private fun packName(name: String) = name.replace(NOT_ALPHANUMERIC, "")

private val NOT_ALPHANUMERIC = Regex("[^A-Za-z0-9]+")
private val PACKED_SEPARATORS = Regex("[|\\]]")
