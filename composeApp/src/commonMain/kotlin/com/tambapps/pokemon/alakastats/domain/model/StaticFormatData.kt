package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.PokemonName

/**
 * What doesn't change while a regulation is played, unlike its [FormatData] (e.g. its popular teams)
 *
 * @property legalPokemons the Pokémon a team of the regulation can have, Megas and forms included. Empty when they
 * aren't known (no regulation, a regulation outside Pokémon Champions): no Pokémon is then left out
 */
data class StaticFormatData(
    val legalPokemons: List<PokemonName>,
) {
    companion object {
        val EMPTY = StaticFormatData(legalPokemons = emptyList())
    }
}
