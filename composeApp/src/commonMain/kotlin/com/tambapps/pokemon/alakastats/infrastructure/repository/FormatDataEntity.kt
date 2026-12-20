package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.FormatData
import com.tambapps.pokemon.alakastats.domain.model.PopularTeam
import kotlinx.serialization.Serializable

@Serializable
data class PopularTeamEntity(
    val name: String = "",
    val pokemons: List<String>
)

/**
 * The data of a format, read from its file. The files used to also have "commonFilters.opponentTeam", the teams
 * proposed as filters: they're the popular teams now. It isn't read anymore, and the apps that still read it take an
 * empty list when it's missing
 */
@Serializable
data class FormatDataEntity(
    val popularPokemons: List<String>,
    val popularTeams: List<PopularTeamEntity> = emptyList()
)

internal fun FormatDataEntity.toDomain() = FormatData(
    popularPokemons = popularPokemons.map { PokemonName(it) },
    // format files may hold an empty team as a template to fill in
    popularTeams = popularTeams
        .filter { it.pokemons.isNotEmpty() }
        .map { team -> PopularTeam(team.name, team.pokemons.map { PokemonName(it) }) }
)
