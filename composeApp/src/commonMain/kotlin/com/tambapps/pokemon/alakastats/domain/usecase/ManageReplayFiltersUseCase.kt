package com.tambapps.pokemon.alakastats.domain.usecase

import com.tambapps.pokemon.alakastats.domain.model.ShowdownBotCheck
import com.tambapps.pokemon.alakastats.ui.model.ReplayFilters

interface ManageReplayFiltersUseCase: ConsultTeamlyticsUseCase {
    val filters: ReplayFilters

    /** Where the search for bots among the team's replays is at, null when they aren't filtered out */
    val botCheck: ShowdownBotCheck?

    /** Filters out the bots known so far when asked to, those found on Showdown then being added to the filters */
    fun applyFilters(filters: ReplayFilters)

}
