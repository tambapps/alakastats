package com.tambapps.pokemon.alakastats.domain.repository

import com.tambapps.pokemon.alakastats.domain.model.StaticPokemonData

interface StaticPokemonDataRepository {

    /** The static data of the Pokémon, empty when it can't be read */
    suspend fun get(): StaticPokemonData

}
