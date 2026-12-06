package com.tambapps.pokemon.alakastats.domain.usecase

import arrow.core.Either
import com.tambapps.pokemon.alakastats.domain.error.GetTeamlyticsError
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsData
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.repository.TeamSetRepository
import com.tambapps.pokemon.alakastats.domain.repository.TeamlyticsRepository
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import kotlin.time.Clock
import kotlin.uuid.Uuid

/**
 * @param teamSetRepository where the sets of the teams created or edited are added, for the damage calc
 */
class EditTeamlyticsUseCase(
    private val teamlyticsRepository: TeamlyticsRepository,
    private val teamSetRepository: TeamSetRepository,
) {

    suspend fun get(id: Uuid) = teamlyticsRepository.get(id)

    suspend fun edit(
        team: Teamlytics,
        name: String,
        pokePaste: PokePaste,
        sdNames: List<UserName>,
        format: Format,
    ): Either<GetTeamlyticsError, Teamlytics> = teamlyticsRepository.save(
        team.copy(
            name = name,
            pokePaste = pokePaste,
            sdNames = sdNames,
            format = format
        ),
        // the team as loaded by the edit screen: changes synced in the meantime are merged
        base = team,
    ).onRight { addSets(it) }

    suspend fun create(
        name: String,
        pokePaste: PokePaste,
        sdNames: List<UserName>,
        format: Format,
        localOnly: Boolean = false,
    ): Either<GetTeamlyticsError, Teamlytics> {
        val teamlytics = Teamlytics(
            id = Uuid.random(),
            name = name,
            pokePaste = pokePaste,
            replays = emptyList(),
            sdNames = sdNames,
            lastUpdatedAt = Clock.System.now(),
            notes = null,
            matchupPlans = emptyList(),
            data = TeamlyticsData(emptyMap()),
            format = format,
            localOnly = localOnly,
        )
        return teamlyticsRepository.save(teamlytics).onRight { addSets(it) }
    }

    // the team is saved even when its sets can't be (e.g. no more space): they're only suggestions of the damage calc
    private suspend fun addSets(team: Teamlytics) {
        teamSetRepository.addFrom(team)
    }
}
