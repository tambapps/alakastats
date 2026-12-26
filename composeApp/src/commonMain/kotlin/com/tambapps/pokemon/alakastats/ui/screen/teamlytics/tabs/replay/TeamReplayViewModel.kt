package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import arrow.core.flatMap
import arrow.core.getOrElse
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.FormatData
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.model.canEditUnseen
import com.tambapps.pokemon.alakastats.domain.model.withYourUnseen
import com.tambapps.pokemon.alakastats.domain.model.containsName
import com.tambapps.pokemon.alakastats.util.isSdNameValid
import com.tambapps.pokemon.alakastats.domain.model.isShowdownReplayUrl
import com.tambapps.pokemon.alakastats.domain.model.isUnidentified
import com.tambapps.pokemon.alakastats.domain.model.unidentifiedPlayerNames
import com.tambapps.pokemon.alakastats.domain.model.unidentifiedReplays
import com.tambapps.pokemon.alakastats.domain.usecase.ManageTeamReplaysUseCase
import com.tambapps.pokemon.alakastats.infrastructure.service.ReplayAnalyticsService
import com.tambapps.pokemon.alakastats.ui.SnackBar
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferencesRepository
import com.tambapps.pokemon.alakastats.ui.model.ReplayListItem
import com.tambapps.pokemon.alakastats.ui.model.ReplaySort
import com.tambapps.pokemon.alakastats.ui.model.groupedBySeries
import com.tambapps.pokemon.alakastats.ui.model.outdatedReplays
import com.tambapps.pokemon.alakastats.ui.model.sortedReplays
import com.tambapps.pokemon.alakastats.ui.model.ungroupedSeriesReplays
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.TeamlyticsFiltersTabViewModel
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TeamReplayViewModel(
    override val useCase: ManageTeamReplaysUseCase,
    private val replayService: ReplayAnalyticsService,
    override val formatData: FormatData?,
    private val preferences: AppPreferencesRepository,
): TeamlyticsFiltersTabViewModel() {
    val team get() = useCase.filteredTeam
    val isReadOnly get() = useCase.isReadOnly

    private companion object {
        val REPLAYS_SEPARATOR_REGEX = Regex("[,\\s]+")
    }
    override var isTabLoading by mutableStateOf(false)
        private set

    var showAddReplayDialog by mutableStateOf(false)
        private set

    var replayUrlsText by mutableStateOf("")
        private set

    var replayNotesText by mutableStateOf("")

    /** The replays the user is asked to confirm the removal of, empty when not asked */
    var replaysToRemove by mutableStateOf<List<ReplayAnalytics>>(emptyList())
        private set

    var replayToNote by mutableStateOf<ReplayAnalytics?>(null)
        private set

    private val scope = CoroutineScope(Dispatchers.Default)

    val hasNoReplaysToShow get() = team.replays.isEmpty() && !isLoading

    /** The team changed from outside of it, e.g. by replays imported from a video */
    fun reloadTeam() {
        scope.launch { useCase.reload() }
    }

    // only the display order: nothing is saved nor synced, and the stats stay the same
    var sort by mutableStateOf(ReplaySort())
        private set

    /** the replays having no player of the team's sdNames, whatever the filters: they may hide them wrongly */
    val unidentifiedReplays by derivedStateOf { useCase.originalTeam.unidentifiedReplays }

    /** the players of the unidentified replays, to add one's name to the team's */
    val unidentifiedPlayerNames by derivedStateOf { useCase.originalTeam.unidentifiedPlayerNames() }

    // only what is shown, as the sort: nothing is saved, and the other tabs don't change
    private var showOnlyUnidentified by mutableStateOf(false)

    /** Whether only the unidentified replays are shown: not anymore once there are none */
    val isShowingOnlyUnidentified get() = showOnlyUnidentified && unidentifiedReplays.isNotEmpty()

    fun updateShowOnlyUnidentified(showOnly: Boolean) {
        showOnlyUnidentified = showOnly
    }

    var showSdNamesDialog by mutableStateOf(false)
        private set

    /** the Showdown names being edited in the dialog, saved only when confirmed */
    var sdNamesDraft by mutableStateOf<List<UserName>>(emptyList())
        private set

    var newSdNameInput by mutableStateOf("")

    /** the players of the unidentified replays not in the draft: one click adds them */
    val sdNameSuggestions get() = unidentifiedPlayerNames.filterNot { sdNamesDraft.containsName(it.name) }

    /** how many replays would stay unidentified with the draft's names */
    val unidentifiedCountWithDraft get() = useCase.originalTeam.replays.count { it.isUnidentified(sdNamesDraft) }

    val canAddNewSdName get() = isSdNameValid(newSdNameInput) && !sdNamesDraft.containsName(UserName(newSdNameInput.trim()))

    fun showSdNamesDialog() {
        sdNamesDraft = useCase.originalTeam.sdNames
        newSdNameInput = ""
        showSdNamesDialog = true
    }

    fun hideSdNamesDialog() {
        showSdNamesDialog = false
    }

    fun addDraftSdName(name: UserName) {
        if (!sdNamesDraft.containsName(name)) sdNamesDraft = sdNamesDraft + name
    }

    fun addNewSdName() {
        if (!canAddNewSdName) return
        addDraftSdName(UserName(newSdNameInput.trim()))
        newSdNameInput = ""
    }

    fun removeDraftSdName(name: UserName) {
        sdNamesDraft = sdNamesDraft - name
    }

    fun saveSdNames(snackBar: SnackBar) {
        val names = sdNamesDraft
        hideSdNamesDialog()
        if (names.isEmpty() || isLoading) return
        isTabLoading = true
        scope.launch {
            val result = useCase.setSdNames(names)
            withContext(Dispatchers.Main) {
                isTabLoading = false
                result.fold(
                    ifLeft = { snackBar.show("Couldn't save the Showdown names: ${it.message}", SnackBar.Severity.ERROR) },
                    ifRight = {
                        val left = unidentifiedReplays.size
                        snackBar.show(
                            if (left == 0) "Saved the Showdown names: all the replays are identified"
                            else "Saved the Showdown names: $left replay(s) still unidentified",
                            if (left == 0) SnackBar.Severity.SUCCESS else SnackBar.Severity.WARNING,
                        )
                    },
                )
            }
        }
    }

    val sortedReplays: List<ReplayAnalytics> by derivedStateOf {
        val replays = team.sortedReplays(sort)
        if (isShowingOnlyUnidentified) replays.filter { it.isUnidentified(team.sdNames) } else replays
    }

    // remembered on this device
    var groupBySeries by mutableStateOf(false)
        private set

    // the list changes with it, and goes back to its top
    var isGroupBySeriesLoaded by mutableStateOf(false)
        private set

    init {
        scope.launch {
            groupBySeries = preferences.get().groupReplaysBySeries
            isGroupBySeriesLoaded = true
        }
    }

    val hasSeries get() = useCase.originalTeam.replays.any { it.bestOf != null }

    val replayItems by derivedStateOf {
        if (groupBySeries) useCase.originalTeam.groupedBySeries(sortedReplays)
        else sortedReplays.map(ReplayListItem::Single)
    }

    /** the best-of-3 replays to reload for them to be grouped */
    val ungroupedSeriesReplays by derivedStateOf { useCase.originalTeam.ungroupedSeriesReplays }

    /** the replays to reload for them to show all the app knows, the ungrouped best-of-3s included */
    val outdatedReplays by derivedStateOf { (useCase.originalTeam.outdatedReplays + ungroupedSeriesReplays).distinct() }

    /** Whether a click on a replay selects it, e.g. to copy the URLs of the selected ones */
    var isSelecting by mutableStateOf(false)
        private set
    /** The references of the selected replays */
    var selectedRefs by mutableStateOf<Set<String>>(emptySet())
        private set

    /** The replays shown, in the order they are: those of a series one after the other */
    private val shownReplays get() = replayItems.flatMap { item ->
        when (item) {
            is ReplayListItem.Single -> listOf(item.replay)
            is ReplayListItem.Series -> item.games
        }
    }

    private val selectableShownReplays get() = shownReplays.filter(::isSelectable)

    val canSelect get() = selectableShownReplays.isNotEmpty()

    /** A viewer of a shared team can only copy the links: there's nothing to do with the replays without one */
    fun isSelectable(replay: ReplayAnalytics) = !isReadOnly || replay.url != null

    fun startSelection() {
        isSelecting = true
    }

    fun stopSelection() {
        isSelecting = false
        selectedRefs = emptySet()
    }

    fun toggleSelection(replay: ReplayAnalytics) {
        if (!isSelectable(replay)) return
        val ref = replay.reference
        selectedRefs = if (ref in selectedRefs) selectedRefs - ref else selectedRefs + ref
    }

    /** Selects the replays, e.g. the games of a series, or unselects them when they all are */
    fun toggleSelection(replays: List<ReplayAnalytics>) {
        val refs = replays.filter(::isSelectable).mapTo(mutableSetOf()) { it.reference }
        selectedRefs = if (selectedRefs.containsAll(refs)) selectedRefs - refs else selectedRefs + refs
    }

    /** Whether all the replays shown that can be selected are */
    val areAllShownSelected get() = selectableShownReplays.let { replays ->
        replays.isNotEmpty() && replays.all { it.reference in selectedRefs }
    }

    fun toggleSelectAll() = toggleSelection(selectableShownReplays)

    /** The selected replays' URLs, in the order they're shown, then those the filters hide */
    fun selectedUrls(): List<String> {
        val shown = shownReplays.filter { it.reference in selectedRefs }
        val shownRefs = shown.mapTo(mutableSetOf()) { it.reference }
        val hidden = useCase.originalTeam.replays.filter { it.reference in selectedRefs && it.reference !in shownRefs }
        return (shown + hidden).mapNotNull { it.url?.removeSuffix(".json") }
    }

    fun applySort(sort: ReplaySort) {
        this.sort = sort
    }

    fun updateGroupBySeries(groupBySeries: Boolean) {
        this.groupBySeries = groupBySeries
        scope.launch { preferences.update { it.copy(groupReplaysBySeries = groupBySeries) } }
    }

    /**
     * Reloads the replays loaded with an older version of the app, in a single change of the team
     */
    fun reloadOutdatedReplays(snackBar: SnackBar) {
        if (isTabLoading) return
        val replays = outdatedReplays
        isTabLoading = true
        scope.launch {
            val reloaded = replays.map { replay ->
                async { replay.showdownUrl?.let { url -> replayService.fetch(url).getOrNull() }?.let { replay to it.completedWith(replay) } }
            }.awaitAll().filterNotNull().toMap()
            val result = useCase.replaceReplays(reloaded)
            withContext(Dispatchers.Main) {
                isTabLoading = false
                result.fold(
                    ifLeft = { snackBar.show("Failed to reload the replays: ${it.message}", SnackBar.Severity.ERROR) },
                    ifRight = {
                        val failed = replays.size - reloaded.size
                        if (failed == 0) snackBar.show("Reloaded ${reloaded.size} replay(s)", SnackBar.Severity.SUCCESS)
                        else snackBar.show("$failed replay(s) couldn't be reloaded", SnackBar.Severity.WARNING)
                    },
                )
            }
        }
    }

    fun showAddReplayDialog() {
        showAddReplayDialog = true
        replayUrlsText = ""
    }

    fun hideAddReplayDialog() {
        showAddReplayDialog = false
        replayUrlsText = ""
    }

    fun hideNoteReplayDialog() {
        replayToNote = null
        replayNotesText = ""
    }

    fun reloadReplay(snackBar: SnackBar, replay: ReplayAnalytics, url: String) {
        if (isLoading) {
            return
        }
        isTabLoading = true
        scope.launch {
            val replayEither = replayService.fetch(url)
            withContext(Dispatchers.Main) {
                isTabLoading = false
                replayEither.flatMap { reloadedReplay ->
                    useCase.replaceReplay(replay, reloadedReplay.completedWith(replay))
                }.fold(
                    ifLeft = {
                        snackBar.show("Failed to reload replay: ${it.message}", SnackBar.Severity.ERROR)
                    },
                    ifRight = { reloadedReplay ->
                        snackBar.show("Successfully reloaded replay", SnackBar.Severity.SUCCESS)
                    }
                )
            }
        }
    }

    fun showRemoveReplayDialog(replay: ReplayAnalytics) {
        replaysToRemove = listOf(replay)
    }

    /** Asks to remove the selected replays, those the filters hide included */
    fun showRemoveSelectionDialog() {
        if (isLoading) return
        replaysToRemove = useCase.originalTeam.replays.filter { it.reference in selectedRefs }
    }

    fun showNoteReplayDialog(replay: ReplayAnalytics) {
        replayToNote = replay
        // to edit them rather than retype them
        replayNotesText = replay.notes.orEmpty()
    }

    fun removeReplays(snackBar: SnackBar) {
        val replays = replaysToRemove
        hideRemoveReplayDialog()
        if (replays.isEmpty() || isLoading) return
        isTabLoading = true
        scope.launch {
            val result = useCase.removeReplays(replays)
            withContext(Dispatchers.Main) {
                isTabLoading = false
                result.fold(
                    ifLeft = { snackBar.show("Couldn't remove the replay(s): ${it.message}", SnackBar.Severity.ERROR) },
                    ifRight = {
                        val remainingRefs = selectedRefs - replays.mapTo(mutableSetOf()) { it.reference }
                        // the selection was removed: nothing left to act on
                        if (selectedRefs.isNotEmpty() && remainingRefs.isEmpty()) stopSelection()
                        else selectedRefs = remainingRefs
                    },
                )
            }
        }
    }

    fun hideRemoveReplayDialog() {
        replaysToRemove = emptyList()
    }

    fun updateReplayUrlsText(text: String) {
        replayUrlsText = text
    }

    fun editNotes(notes: String?) {
        val replayToNote = this.replayToNote ?: return
        editNotes(replayToNote, notes)
    }

    fun editNotes(replayToNote: ReplayAnalytics, notes: String?) {
        scope.launch {
            useCase.replaceReplay(replayToNote, replayToNote.copy(notes = notes))
        }
        hideNoteReplayDialog()
    }

    /** The unseen Pokémon being told for a replay, null when the dialog is closed */
    var unseenEdition by mutableStateOf<UnseenEdition?>(null)
        private set

    fun showUnseenDialog(replay: ReplayAnalytics) {
        if (!team.canEditUnseen(replay)) return
        unseenEdition = UnseenEdition.of(team, replay)
    }

    fun hideUnseenDialog() {
        unseenEdition = null
    }

    fun toggleUnseen(pokemon: PokemonName) {
        unseenEdition = unseenEdition?.toggle(pokemon)
    }

    fun saveUnseen(snackBar: SnackBar) {
        val edition = unseenEdition ?: return
        hideUnseenDialog()
        val edited = team.withYourUnseen(edition.replay, edition.unseen)
        if (edited == edition.replay || isLoading) return
        isTabLoading = true
        scope.launch {
            val result = useCase.replaceReplay(edition.replay, edited)
            withContext(Dispatchers.Main) {
                isTabLoading = false
                result.onLeft { snackBar.show("Couldn't save your selection: ${it.message}", SnackBar.Severity.ERROR) }
            }
        }
    }

    // manually entered replays are already built, they just have to be saved
    fun saveManualReplay(snackBar: SnackBar, replay: ReplayAnalytics) {
        if (isLoading) {
            return
        }
        isTabLoading = true
        // an edited replay keeps its reference
        val replacing = useCase.originalTeam.replays.find { it.reference == replay.reference }
        scope.launch {
            val error =
                if (replacing != null) useCase.replaceReplay(replacing, replay).leftOrNull()
                else useCase.addReplays(listOf(replay)).leftOrNull()
            val action = if (replacing != null) "edit" else "add"
            withContext(Dispatchers.Main) {
                isTabLoading = false
                if (error != null) {
                    snackBar.show("Couldn't $action replay: ${error.message}", SnackBar.Severity.ERROR)
                } else {
                    snackBar.show("Successfully ${action}ed replay", SnackBar.Severity.SUCCESS)
                }
            }
        }
    }

    fun addReplays(snackBar: SnackBar) {
        if (isLoading) {
            return
        }
        isTabLoading = true
        // need to be here because after we're clearing the text
        val urls = parseReplayUrls(replayUrlsText)
        scope.launch {
            val results = urls.map { url ->
                async {
                    replayService.fetch(url).getOrElse { error ->
                        withContext(Dispatchers.Main) {
                            snackBar.show("Failed to fetch replay: ${error.message}", SnackBar.Severity.ERROR)
                        }
                        null
                    }
                }
            }.awaitAll()
                .filterNotNull()
                .distinctBy { it.reference }

            val duplicates = results.filter { resultReplay -> useCase.originalTeam.replays.any { it.reference == resultReplay.reference } }
            val error =
                if (duplicates.size < results.size) useCase.addReplays(results - duplicates).leftOrNull()
                else null
            withContext(Dispatchers.Main) {
                isTabLoading = false
                when {
                    error != null -> snackBar.show("Couldn't add replay: ${error.message}", SnackBar.Severity.ERROR)
                    duplicates.size == results.size -> snackBar.show(if (duplicates.size == 1) "The replay was already added" else "The replays were already added")
                    duplicates.isNotEmpty() -> snackBar.show("Added replays (some replay(s) were already added)")
                }
            }
        }
        hideAddReplayDialog()
    }

    private fun parseReplayUrls(text: String): List<String> {
        return text
            .splitToSequence(REPLAYS_SEPARATOR_REGEX)
            .map { it.trim() }
            .map { if (it.contains("?")) it.substringBefore("?") else it }
            .filter { it.isNotBlank() && isValidReplayUrl(it) }
            .toList()
    }

    private fun isValidReplayUrl(url: String): Boolean {
        return isValidUrl(url) && isShowdownReplayUrl(url)
    }

    private fun isValidUrl(s: String) = try {
        Url(s) // will throw IllegalArgumentException if invalid
        true
    } catch (_: IllegalArgumentException) {
        false
    }
    fun getValidationMessage(): String? {
        if (replayUrlsText.isBlank()) return null

        val urls = parseReplayUrls(replayUrlsText)
        val totalUrls = replayUrlsText
            .split(REPLAYS_SEPARATOR_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .size

        return when {
            urls.isEmpty() && totalUrls > 0 -> "No valid replay URLs found"
            urls.size < totalUrls -> "${urls.size}/${totalUrls} valid URLs found"
            urls.isNotEmpty() -> "${urls.size} valid URLs found"
            else -> null
        }
    }
}