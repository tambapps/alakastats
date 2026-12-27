package com.tambapps.pokemon.alakastats.infrastructure.showdown

import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.model.nameOf

/**
 * A Pokémon of a team sheet: an open team sheet Showdown shows (`|showteam|`), or the team the user searched with
 * @property nature e.g. Adamant, null when the sheet doesn't say
 */
data class TeamSheetPokemon(
    val species: String,
    val item: String?,
    val ability: String?,
    val moves: List<String>,
    val nature: String?,
)

/**
 * Reads a team in Showdown's packed format (see [toShowdownPackedTeam]), as `|showteam|` gives it: one Pokémon per
 * `]`, each one `NICKNAME|SPECIES|ITEM|ABILITY|MOVES|NATURE|…`, the species empty when it's the nickname, the names
 * without their spaces (SitrusBerry, FakeOut)
 */
fun parsePackedTeam(packed: String?): List<TeamSheetPokemon> {
    if (packed.isNullOrBlank()) return emptyList()
    return packed.split(']').mapNotNull { set ->
        val fields = set.split('|')
        val species = fields.getOrNull(1)?.ifBlank { null } ?: fields.getOrNull(0)?.ifBlank { null } ?: return@mapNotNull null
        TeamSheetPokemon(
            species = species,
            item = fields.getOrNull(2)?.ifBlank { null }?.let(::unpackName),
            ability = fields.getOrNull(3)?.ifBlank { null }?.let(::unpackName),
            moves = fields.getOrNull(4).orEmpty().split(',').filter { it.isNotBlank() }.map(::unpackName),
            nature = fields.getOrNull(5)?.ifBlank { null },
        )
    }
}

/** The sheet with the names of the Pokédex: the packed ones, or Showdown's ids, don't have their spaces nor punctuation */
fun TeamSheetPokemon.withNamesOf(pokedex: Pokedex) = copy(
    item = item?.let { pokedex.nameOf(ItemName(it)).value },
    ability = ability?.let { pokedex.nameOf(AbilityName(it)).value },
    moves = moves.map { pokedex.nameOf(MoveName(it)).value },
)

/**
 * The sheet of a Pokémon seen in battle, whose species may be its Mega Evolution or its forme hidden at team preview.
 * The sheet's species has no punctuation when the Pokémon has a nickname (RotomWash)
 */
fun List<TeamSheetPokemon>.sheetOf(species: String): TeamSheetPokemon? =
    find { showdownId(it.species) == showdownId(species) }
        ?: find { isSameSpecies(it.species, species) || isSameSpecies(species, it.species) }
        // the Mega of a forme doesn't always have its name: Floette-Eternal's is Floette-Mega
        ?: species.substringBefore("-Mega", "").ifEmpty { null }
            ?.let { base -> find { showdownId(it.species).startsWith(showdownId(base)) } }

// the packed names lose their spaces and punctuation, not their capitals: SitrusBerry, FakeOut. Not always the right
// name (WillOWisp, GoodasGold), which only the Pokédex tells: see withNamesOf
private fun unpackName(name: String): String = buildString {
    for ((i, c) in name.withIndex()) {
        val previous = name.getOrNull(i - 1)
        if (c.isUpperCase() && previous != null && (previous.isLowerCase() || previous.isDigit())) append(' ')
        append(c)
    }
}
