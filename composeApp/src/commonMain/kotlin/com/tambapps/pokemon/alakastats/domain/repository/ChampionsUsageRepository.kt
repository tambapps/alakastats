package com.tambapps.pokemon.alakastats.domain.repository

import arrow.core.Either
import com.tambapps.pokemon.alakastats.domain.error.LoadChampionsUsageError
import com.tambapps.pokemon.alakastats.domain.model.Cached
import com.tambapps.pokemon.alakastats.domain.model.PokemonUsage
import com.tambapps.pokemon.alakastats.domain.model.UsageRanking

interface ChampionsUsageRepository {

    suspend fun cachedRanking(): Cached<UsageRanking>?

    suspend fun fetchRanking(): Either<LoadChampionsUsageError, Cached<UsageRanking>>

    suspend fun cachedPokemon(id: String): Cached<PokemonUsage>?

    suspend fun fetchPokemon(id: String): Either<LoadChampionsUsageError, Cached<PokemonUsage>>
}
