package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.PokemonName

/**
 * What doesn't change about the Pokémon, whatever the format
 *
 * @property battleOnlyForms the forms only taken in battle, under conditions (e.g. Morpeko-Hangry, Aegislash-Blade,
 * Castform-Sunny): not forms a team can have. Megas aside, being battle forms of their own
 */
data class StaticPokemonData(
    val battleOnlyForms: List<PokemonName>,
) {
    companion object {
        val EMPTY = StaticPokemonData(battleOnlyForms = emptyList())
    }
}
