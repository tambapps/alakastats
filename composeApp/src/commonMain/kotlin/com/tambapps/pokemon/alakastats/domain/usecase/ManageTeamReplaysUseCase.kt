package com.tambapps.pokemon.alakastats.domain.usecase

import arrow.core.Either
import com.tambapps.pokemon.alakastats.domain.error.DomainError
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.UserName

interface ManageTeamReplaysUseCase: ManageReplayFiltersUseCase, ConsultTeamlyticsUseCase {

    /** The reference of the replay to scroll to, null for none */
    val replayRefToShow: String?

    fun onReplayShown()

    suspend fun addReplays(replays: List<ReplayAnalytics>): Either<DomainError, Unit>

    /** Removes the replays in a single change of the team */
    suspend fun removeReplays(replays: List<ReplayAnalytics>): Either<DomainError, Unit>

    suspend fun replaceReplay(original: ReplayAnalytics, replay: ReplayAnalytics): Either<DomainError, Unit>

    /**
     * Replaces several replays in a single change of the team
     *
     * @param replacements the new version of each replay
     */
    suspend fun replaceReplays(replacements: Map<ReplayAnalytics, ReplayAnalytics>): Either<DomainError, Unit>

    /** Changes the team's Showdown names, e.g. to add a player's of the unidentified replays */
    suspend fun setSdNames(names: List<UserName>): Either<DomainError, Unit>

    /** Loads the team again, changed from outside of it, e.g. by replays imported from a video */
    suspend fun reload() {}

}