package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsPreview
import com.tambapps.pokemon.alakastats.domain.usecase.ManageTeamlyticsListUseCase
import com.tambapps.pokemon.alakastats.infrastructure.cloud.ShareRole
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferences
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferencesRepository
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownClient
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownRating
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownRatingsClient
import com.tambapps.pokemon.alakastats.infrastructure.showdown.showdownId
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownSearch
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownStatus
import com.tambapps.pokemon.alakastats.infrastructure.showdown.toShowdownPackedTeam
import com.tambapps.pokemon.alakastats.infrastructure.sync.TeamSyncService
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

/**
 * The Play section: the login to Showdown, then the lobby, where a team of the user looks for a match of its format
 */
class PlayViewModel(
    private val client: ShowdownClient,
    private val teamsUseCase: ManageTeamlyticsListUseCase,
    private val syncService: TeamSyncService,
    private val ratingsClient: ShowdownRatingsClient,
    private val preferences: AppPreferencesRepository,
) : ViewModel() {

    val status: StateFlow<ShowdownStatus> = client.status
    val isRestoringSession: StateFlow<Boolean> = client.isRestoringSession
    /** Whether the login lasts between launches, not on the web */
    val isSessionKept: Boolean get() = client.isSessionKept
    val search: StateFlow<ShowdownSearch> = client.search
    val battleRooms: StateFlow<List<String>> = client.battleRooms
    /** The room of each battle starting, to open it */
    val battleStarts: SharedFlow<String> = client.battleStarts

    var name by mutableStateOf("")
    var password by mutableStateOf("")
    var isLoggingIn by mutableStateOf(false)
        private set
    var loginError by mutableStateOf<String?>(null)
        private set

    /** The teams the user can play: not the shared ones they can only view, who couldn't add the replays */
    var teams by mutableStateOf<List<TeamlyticsPreview>>(emptyList())
        private set
    var isLoadingTeams by mutableStateOf(true)
        private set
    /** The team chosen, which [selectedTeam] is once loaded */
    var selectedTeamId by mutableStateOf<Uuid?>(null)
        private set
    var selectedTeam by mutableStateOf<Teamlytics?>(null)
        private set
    var isLoadingTeam by mutableStateOf(false)
        private set
    /** Whether the matches searched are best of 3, kept between launches */
    var bestOf3 by mutableStateOf(AppPreferences().playBestOf3)
        private set

    fun changeBestOf3(bestOf3: Boolean) {
        this.bestOf3 = bestOf3
        viewModelScope.launch { preferences.update { it.copy(playBestOf3 = bestOf3) } }
    }

    /** Whether the search may match the user with a bot, kept between launches */
    var allowBots by mutableStateOf(AppPreferences().playAllowBots)
        private set

    fun changeAllowBots(allow: Boolean) {
        allowBots = allow
        viewModelScope.launch { preferences.update { it.copy(playAllowBots = allow) } }
    }

    /** Whether the replays of the battles played are private on Showdown, kept between launches */
    var privateReplays by mutableStateOf(AppPreferences().playPrivateReplays)
        private set

    fun changePrivateReplays(isPrivate: Boolean) {
        privateReplays = isPrivate
        viewModelScope.launch { preferences.update { it.copy(playPrivateReplays = isPrivate) } }
    }

    /** The names of the players whose messages the battles' chat hides, kept between launches */
    var hiddenChatUsers by mutableStateOf<List<String>>(emptyList())
        private set

    /** Shows the messages of a player hidden from the battles' chat again */
    fun showChatFrom(name: String) {
        viewModelScope.launch { preferences.update { it.copy(playHiddenChatUsers = it.playHiddenChatUsers - name) } }
    }

    /** Whether the search was asked and Showdown hasn't answered yet: it checks the team first */
    var isStartingSearch by mutableStateOf(false)
        private set

    /** What Showdown told the user, e.g. why it rejected the team, until dismissed */
    var popup by mutableStateOf<String?>(null)
        private set

    private var openedWithTeamId: Uuid? = null
    private var isOpened = false
    private var teamJob: Job? = null

    /** The format's id on Showdown, null when the team's format isn't on Showdown */
    val formatId: String?
        get() = selectedTeam?.format?.let { if (bestOf3) it.showdownBo3Id else it.showdownId }

    /** The logged in user's ratings on Showdown's ladders, by format id, null while not known */
    var ratings by mutableStateOf<Map<String, ShowdownRating>?>(null)
        private set
    private var ratingsUserId: String? = null

    /** The user's rating in the format searched, null when unranked in it (or not known yet) */
    val rating: ShowdownRating? get() = formatId?.let { ratings?.get(it) }

    /** Reads the user's ratings again, e.g. after a battle: kept until they're read, for the same user */
    fun loadRatings(userName: String) {
        val userId = showdownId(userName)
        if (userId != ratingsUserId) {
            ratings = null
            ratingsUserId = userId
        }
        viewModelScope.launch {
            val read = ratingsClient.ratings(userName) ?: return@launch
            if (ratingsUserId == userId) ratings = read
        }
    }

    // whether the search going on was made here, rather than elsewhere with the same account, e.g. on Showdown's website
    private var isOwnSearch by mutableStateOf(false)

    init {
        viewModelScope.launch { client.popups.collect { popup = it } }
        // cancelled, or a match was found
        viewModelScope.launch { client.search.collect { if (!it.isSearching) isOwnSearch = false } }
        viewModelScope.launch {
            val saved = preferences.get()
            allowBots = saved.playAllowBots
            bestOf3 = saved.playBestOf3
            privateReplays = saved.playPrivateReplays
        }
        // also those hidden from a battle's screen, opened from the lobby
        viewModelScope.launch { preferences.updates.collect { hiddenChatUsers = it.playHiddenChatUsers } }
        client.connect()
    }

    /**
     * Loads the teams, choosing the given one, else the last one chosen. Once for the screen: not again when it's
     * composed again
     */
    fun open(teamId: Uuid?) {
        if (isOpened && teamId == openedWithTeamId) return
        isOpened = true
        openedWithTeamId = teamId
        viewModelScope.launch {
            isLoadingTeams = true
            val roles = syncService.sharing.value
            teams = teamsUseCase.list()
                .filter { roles[it.id] != ShareRole.VIEWER }
                .sortedByDescending { it.lastUpdatedAt }
            isLoadingTeams = false
            val toSelect = teams.find { it.id == teamId } ?: teams.find { it.id == lastTeamId } ?: teams.firstOrNull()
            toSelect?.let(::selectTeam)
        }
    }

    fun selectTeam(preview: TeamlyticsPreview) {
        if (selectedTeamId == preview.id) return
        selectedTeamId = preview.id
        lastTeamId = preview.id
        teamJob?.cancel()
        teamJob = viewModelScope.launch {
            isLoadingTeam = true
            selectedTeam = teamsUseCase.get(preview.id).fold(
                {
                    popup = "Couldn't load the team ${preview.name}"
                    null
                },
                { it },
            )
            isLoadingTeam = false
        }
    }

    fun connect() = client.connect()

    fun login() {
        if (isLoggingIn) return
        isLoggingIn = true
        loginError = null
        viewModelScope.launch {
            client.login(name.trim(), password)
                .onLeft { loginError = it }
                .onRight { password = "" }
            isLoggingIn = false
        }
    }

    fun logout() {
        viewModelScope.launch { client.logout() }
    }

    fun searchMatch() {
        val team = selectedTeam ?: return
        val formatId = formatId ?: return
        if (isStartingSearch) return
        isStartingSearch = true
        viewModelScope.launch {
            try {
                coroutineScope {
                    // until Showdown says it searches, refuses the team or starts a battle: listened to before sending,
                    // for a quick answer not to be missed
                    val answer = async(start = CoroutineStart.UNDISPATCHED) {
                        withTimeoutOrNull(30.seconds) {
                            merge(client.search.filter { it.isSearching }, client.popups, client.battleStarts).first()
                        }
                    }
                    if (!client.search(formatId, team.pokePaste.toShowdownPackedTeam(), team.id, allowBots)) {
                        answer.cancel()
                        popup = "Not connected to Showdown"
                    } else answer.await()
                }
            } finally {
                // not when Showdown refused the team
                isOwnSearch = client.search.value.isSearching
                isStartingSearch = false
            }
        }
    }

    /** Whether leaving the lobby must cancel the search first, see [leaveLobby] */
    val mustCancelToLeave: Boolean
        get() = isStartingSearch || isOwnSearch || isLeavingLobby

    /** Whether the search is being cancelled for the lobby to be left */
    var isLeavingLobby by mutableStateOf(false)
        private set

    /**
     * Cancels the search, which would go on unseen, then leaves the lobby with [leave]. Showdown may have found a match
     * before it knows: the lobby stays a little, for the battle to open, and isn't left if it does
     */
    fun leaveLobby(leave: () -> Unit) {
        if (isLeavingLobby) return
        isLeavingLobby = true
        viewModelScope.launch {
            val battle = async(start = CoroutineStart.UNDISPATCHED) { client.battleStarts.first() }
            // a search Showdown is still checking the team of can't be cancelled. A dropped connection cancels it
            combine(snapshotFlow { isStartingSearch }, client.status) { isStarting, status ->
                !isStarting || status !is ShowdownStatus.Connected
            }.first { it }
            if (isOwnSearch) {
                client.cancelSearch()
                withTimeoutOrNull(LATE_MATCH_DELAY) { battle.join() }
            }
            val isBattleStarted = battle.isCompleted
            battle.cancel()
            isLeavingLobby = false
            if (!isBattleStarted) leave()
        }
    }

    fun cancelSearch() {
        viewModelScope.launch { client.cancelSearch() }
    }

    fun dismissPopup() {
        popup = null
    }

    private companion object {
        /** the team last chosen, chosen again when the lobby opens again */
        var lastTeamId: Uuid? = null
        // the time for Showdown to receive the search's cancellation, and for the battle it just started to be received
        val LATE_MATCH_DELAY = 2.seconds
    }
}
