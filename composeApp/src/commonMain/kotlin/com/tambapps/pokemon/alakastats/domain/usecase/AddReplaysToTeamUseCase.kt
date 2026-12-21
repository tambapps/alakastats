package com.tambapps.pokemon.alakastats.domain.usecase

import arrow.core.Either
import arrow.core.raise.Raise
import arrow.core.raise.either
import com.tambapps.pokemon.alakastats.domain.error.DomainError
import com.tambapps.pokemon.alakastats.domain.error.LoadTeamError
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsPreview
import com.tambapps.pokemon.alakastats.domain.model.withComputedElo
import com.tambapps.pokemon.alakastats.domain.repository.TeamlyticsRepository
import com.tambapps.pokemon.alakastats.util.insertInChain
import kotlin.uuid.Uuid

/**
 * Adds replays to a team from outside of it, e.g. public Showdown replays
 */
class AddReplaysToTeamUseCase(private val repository: TeamlyticsRepository) {

    suspend fun listTeams(): List<TeamlyticsPreview> = repository.listPreviews()

    /**
     * Adds the replays the team doesn't have yet, as the team's screen does: the games of a series next to each other
     *
     * @return how many were added, the others being in the team already
     */
    suspend fun add(teamId: Uuid, replays: List<ReplayAnalytics>): Either<DomainError, Int> = either {
        val team = repository.get(teamId).bind()
        val newReplays = replays.distinctBy { it.reference }
            .filter { replay -> team.replays.none { it.reference == replay.reference } }
        if (newReplays.isEmpty()) return@either 0
        val teamReplays = team.replays.toMutableList()
        teamReplays.insertInChain(newReplays, reference = { it.reference }, nextReference = { it.nextBattleRef })
        repository.save(team.copy(replays = teamReplays.withComputedElo()), base = team).bind()
        newReplays.size
    }

    /** The notes of a replay of the team, null when it has none */
    suspend fun notesOf(teamId: Uuid, replayRef: String): Either<DomainError, String?> = either {
        replayOf(repository.get(teamId).bind(), replayRef).notes
    }

    /**
     * Sets the notes of a replay of the team, e.g. of a game just played and added to it, as the team's screen does
     * @param notes null or blank for none
     */
    suspend fun setNotes(teamId: Uuid, replayRef: String, notes: String?): Either<DomainError, Unit> = either {
        val team = repository.get(teamId).bind()
        val replay = replayOf(team, replayRef)
        val newNotes = notes?.ifBlank { null }
        if (replay.notes == newNotes) return@either
        val replays = team.replays.map { if (it === replay) it.copy(notes = newNotes) else it }
        repository.save(team.copy(replays = replays), base = team).bind()
    }

    private fun Raise<DomainError>.replayOf(team: Teamlytics, replayRef: String): ReplayAnalytics =
        team.replays.find { it.reference == replayRef }
            ?: raise(LoadTeamError("The replay isn't in ${team.name} anymore", null))
}
