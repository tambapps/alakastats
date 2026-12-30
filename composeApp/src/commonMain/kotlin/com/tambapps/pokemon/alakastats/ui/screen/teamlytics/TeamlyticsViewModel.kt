package com.tambapps.pokemon.alakastats.ui.screen.teamlytics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import arrow.core.Either
import arrow.core.raise.either
import arrow.core.right
import androidx.lifecycle.ViewModel
import com.tambapps.pokemon.alakastats.domain.error.DomainError
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.FormatData
import com.tambapps.pokemon.alakastats.domain.model.MatchupPlan
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.ShowdownBotCheck
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsData
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsNotes
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.model.withComputedElo
import com.tambapps.pokemon.alakastats.domain.model.withContext
import com.tambapps.pokemon.alakastats.domain.repository.FormatDataRepository
import com.tambapps.pokemon.alakastats.domain.repository.ShowdownBotRepository
import com.tambapps.pokemon.alakastats.domain.usecase.ConsultTeamlyticsUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ManageMatchupPlansUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ManageTeamOverviewUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ManageTeamReplaysUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ManageTeamlyticsUseCase
import com.tambapps.pokemon.alakastats.infrastructure.cloud.ShareRole
import com.tambapps.pokemon.alakastats.infrastructure.sync.TeamSyncService
import com.tambapps.pokemon.alakastats.ui.composables.PagerViewModel
import com.tambapps.pokemon.alakastats.ui.model.ReplayFilters
import com.tambapps.pokemon.alakastats.util.insertInChain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.uuid.Uuid

sealed class TeamState {
    data object Loading : TeamState()
    data class Loaded(val team: Teamlytics, val formatData: FormatData?) : TeamState()
    data class Error(val error: DomainError) : TeamState()
}

class TeamlyticsViewModel(
    private val teamId: Uuid,
    private val useCase: ManageTeamlyticsUseCase,
    val formatDataRepository: FormatDataRepository,
    private val syncService: TeamSyncService,
    private val botRepository: ShowdownBotRepository,
) : ViewModel(), ConsultTeamlyticsUseCase, ManageTeamReplaysUseCase, ManageTeamOverviewUseCase,
    ManageMatchupPlansUseCase, PagerViewModel {

    private val scope = CoroutineScope(Dispatchers.Default)
    private val syncChangesJob: Job
    var teamState by mutableStateOf<TeamState>(TeamState.Loading)
        private set
    override var filters by mutableStateOf(ReplayFilters())
        private set
    override var botCheck by mutableStateOf<ShowdownBotCheck?>(null)
        private set
    private var botCheckJob: Job? = null

    override var scrollToTopIndex by mutableStateOf<Int?>(null)

    override var replayRefToShow by mutableStateOf<String?>(null)
        private set
    private var requestedReplayRef: String? = null

    /**
     * Asks the replays tab to scroll to a replay. Only once per replay: coming back to this screen from another one
     * shouldn't move the list the user scrolled
     */
    fun showReplay(replayRef: String?) {
        if (replayRef == requestedReplayRef) return
        requestedReplayRef = replayRef
        replayRefToShow = replayRef
    }

    override fun onReplayShown() {
        replayRefToShow = null
    }

    override val originalTeam: Teamlytics
        get() = (teamState as TeamState.Loaded).team

    val formatData get() = (teamState as TeamState.Loaded).formatData

    override val filteredTeam: Teamlytics
        get() = _filteredTeam ?: originalTeam

    override val hasFilteredReplays get() = filters.hasAny()

    override var isApplyingFiltersLoading by mutableStateOf(false)
        private set

    private var _filteredTeam by mutableStateOf<Teamlytics?>(null)

    override var isReadOnly by mutableStateOf(syncService.isReadOnly(teamId))
        private set

    init {
        loadTeam()
        // the team may have been changed on another device
        syncService.syncIfStale()
        syncChangesJob = scope.launch {
            launch {
                syncService.teamsChanged.collect { teamIds ->
                    if (teamId in teamIds) refreshTeam()
                }
            }
            // the owner can change the user's role at any time
            launch {
                syncService.sharing.collect { roles ->
                    withContext(Dispatchers.Main) { isReadOnly = roles[teamId] == ShareRole.VIEWER }
                }
            }
        }
    }

    override fun onCleared() {
        syncChangesJob.cancel()
        botCheckJob?.cancel()
    }

    /**
     * Reloads the team changed by a sync, keeping the filters
     */
    private suspend fun refreshTeam() {
        val team = useCase.get(teamId).getOrNull() ?: return
        withContext(Dispatchers.Main) {
            teamState = TeamState.Loaded(team, (teamState as? TeamState.Loaded)?.formatData)
            onReplaysModified()
        }
    }

    override suspend fun reload() = refreshTeam()

    private fun loadTeam() {
        scope.launch {
            val teamlyticsResult = useCase.get(teamId)

            val formatData = teamlyticsResult.getOrNull()
                ?.format
                ?.takeIf { it.isRegulation }
                ?.let { formatDataRepository.get(it) }
                ?.getOrNull()
            withContext(Dispatchers.Main) {
                teamState = teamlyticsResult.fold(
                    ifLeft = { TeamState.Error(it) },
                    ifRight = { TeamState.Loaded(it, formatData) }
                )
            }
        }
    }

    override fun applyFilters(filters: ReplayFilters) {
        val noBotsChanged = filters.noBots != this.filters.noBots
        filterReplays(filters)
        if (noBotsChanged) checkBots()
    }

    /** Looks for the bots among the players of the team's replays, when filtering them out */
    private fun checkBots() {
        botCheckJob?.cancel()
        // on the main thread, as the repository needs
        botCheckJob = scope.launch(Dispatchers.Main) {
            botCheck = null
            if (!filters.noBots) return@launch
            val userNames = originalTeam.replays.flatMap { replay -> replay.showdownPlayers.map { it.name.value } }
            val check = botRepository.check(userNames) {
                // the ones already known at once, but the ones found only at the end: each change of the filters goes
                // back to the top of the list and computes the stats again
                if (botCheck == null) leaveOutBots(it.bots)
                botCheck = it
            }
            leaveOutBots(check.bots)
        }
    }

    private fun leaveOutBots(bots: Set<String>) {
        if (filters.noBots && filters.bots != bots) filterReplays(filters.copy(bots = bots))
    }

    private fun filterReplays(filters: ReplayFilters) {
        this.filters = filters
        isApplyingFiltersLoading = true
        scope.launch {
            reloadFilteredTeam()
            withContext(Dispatchers.Main) {
                isApplyingFiltersLoading = false
            }
        }
    }

    override suspend fun addReplays(replays: List<ReplayAnalytics>): Either<DomainError, Unit> {
        val currentTeam = originalTeam
        val teamReplays = currentTeam.replays.toMutableList()
        teamReplays.insertInChain(replays, reference = { it.reference }, nextReference = { it.nextBattleRef })

        return save(currentTeam.copy(replays = teamReplays.withComputedElo())).also { onReplaysModified() }
    }

    override suspend fun setMatchupPlans(matchupPlans: List<MatchupPlan>): Either<DomainError, Unit> {
        val currentTeam = originalTeam
        return save(currentTeam.copy(matchupPlans = matchupPlans)).also { onReplaysModified() }
    }

    override fun export(team: Teamlytics) = useCase.export(team)

    override suspend fun removeReplays(replays: List<ReplayAnalytics>): Either<DomainError, Unit> {
        val currentTeam = originalTeam
        val refs = replays.mapTo(mutableSetOf()) { it.reference }
        return save(currentTeam.copy(replays = currentTeam.replays.filter { it.reference !in refs })).also { onReplaysModified() }
    }

    override suspend fun replaceReplay(original: ReplayAnalytics, replay: ReplayAnalytics): Either<DomainError, Unit> {
        val currentTeam = originalTeam
        val replayIndex = currentTeam.replays.indexOf(original)
        val replays = currentTeam.replays.mapIndexed { index, r ->
            if (index == replayIndex) replay else r
        }
        return save(currentTeam.copy(replays = replays.withComputedElo())).also { onReplaysModified() }
    }

    override suspend fun replaceReplays(replacements: Map<ReplayAnalytics, ReplayAnalytics>): Either<DomainError, Unit> {
        if (replacements.isEmpty()) return Unit.right()
        val currentTeam = originalTeam
        val replays = currentTeam.replays.map { replacements[it] ?: it }
        return save(currentTeam.copy(replays = replays.withComputedElo())).also { onReplaysModified() }
    }

    override suspend fun setSdNames(names: List<UserName>): Either<DomainError, Unit> {
        val currentTeam = originalTeam
        val sdNames = names.distinctBy { it.value.lowercase() }
        if (sdNames == currentTeam.sdNames) return Unit.right()
        // the filters match the replays with the team's player, which changes for the replays now (un)identified
        return save(currentTeam.copy(sdNames = sdNames)).also { onReplaysModified() }
    }

    /**
     * @param team the team when the edition of the notes started: what was saved since is merged
     */
    override suspend fun setNotes(team: Teamlytics, notes: TeamlyticsNotes?): Either<DomainError, Unit> {
        return save(team.copy(notes = notes), base = team)
    }

    override suspend fun setData(
        team: Teamlytics,
        data: TeamlyticsData
    ): Either<DomainError, Unit> {
        val currentTeam = this.originalTeam
        return save(currentTeam.copy(data = data))
    }

    /**
     * @param base the version [team] was changed from: what was saved since (e.g. by a sync) is merged
     */
    private suspend fun save(team: Teamlytics, base: Teamlytics = originalTeam): Either<DomainError, Unit> = either {
        val updatedTeam = useCase.save(team, base).bind()
        withContext(Dispatchers.Main) {
            teamState = TeamState.Loaded(updatedTeam, (teamState as? TeamState.Loaded)?.formatData)
        }
    }

    private fun onReplaysModified() {
        reloadFilteredTeam()
        // the new replays may have bots
        if (filters.noBots) checkBots()
    }

    private fun reloadFilteredTeam() {
        _filteredTeam =
            if (hasFilteredReplays) originalTeam.copy(
                replays = originalTeam.withContext { originalTeam.replays.filter { filters.matches(it) } }
            )
            else originalTeam
    }
}