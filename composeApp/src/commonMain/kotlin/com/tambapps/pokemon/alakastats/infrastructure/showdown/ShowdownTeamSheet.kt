package com.tambapps.pokemon.alakastats.infrastructure.showdown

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

/** The sheet of a Pokémon seen in battle, whose species may be its Mega Evolution or its forme hidden at team preview */
fun List<TeamSheetPokemon>.sheetOf(species: String): TeamSheetPokemon? =
    find { it.species == species } ?: find { isSameSpecies(it.species, species) || isSameSpecies(species, it.species) }

// the packed names lose their spaces, not their capitals: SitrusBerry, FakeOut, U-turn
private fun unpackName(name: String): String = buildString {
    for ((i, c) in name.withIndex()) {
        val previous = name.getOrNull(i - 1)
        if (c.isUpperCase() && previous != null && (previous.isLowerCase() || previous.isDigit())) append(' ')
        append(c)
    }
}
