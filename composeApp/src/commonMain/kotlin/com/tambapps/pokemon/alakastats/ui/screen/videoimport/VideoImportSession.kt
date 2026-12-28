package com.tambapps.pokemon.alakastats.ui.screen.videoimport

import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsPreview
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattle
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleNames
import com.tambapps.pokemon.alakastats.domain.recorder.VideoReadProgress
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorder
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorderNames
import com.tambapps.pokemon.alakastats.domain.recorder.VideoUnknownNickname
import com.tambapps.pokemon.alakastats.domain.recorder.matchingSide
import com.tambapps.pokemon.alakastats.domain.recorder.matchingTeam
import com.tambapps.pokemon.alakastats.domain.recorder.missingInManualReplay
import com.tambapps.pokemon.alakastats.domain.recorder.replayReference
import com.tambapps.pokemon.alakastats.domain.recorder.toReplay
import com.tambapps.pokemon.alakastats.domain.recorder.videoBattleNames
import com.tambapps.pokemon.alakastats.domain.recorder.videoRecorderNames
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import com.tambapps.pokemon.alakastats.domain.repository.TeamlyticsRepository
import com.tambapps.pokemon.alakastats.domain.usecase.AddReplaysToTeamUseCase
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.uuid.Uuid

sealed interface VideoImportState {
    data object Idle : VideoImportState

    /** @param progress null until the video starts being read */
    data class Reading(val videoName: String, val progress: VideoReadProgress?) : VideoImportState

    /** @param teams the teams of the app, for each battle to be saved in one of them */
    data class Read(
        val videoName: String,
        val battles: List<ImportedVideoBattle>,
        val teams: List<TeamlyticsPreview>,
    ) : VideoImportState {
        /** The battles that will be saved */
        val toSave get() = battles.filter { it.checked && !it.saved }
    }

    data class Failed(val videoName: String, val message: String) : VideoImportState
}

/**
 * A battle of the video, and its replay
 *
 * @param team the team it will be saved in, null when no team of the app is the one played
 * @param replay null without a team
 * @param checked whether it will be saved
 * @param reviewed whether the user reviewed the replay: its warnings are no longer a concern
 * @param nicknames the species ids the user told for the opponent's nicknames the battle doesn't tell
 */
data class ImportedVideoBattle(
    val battle: VideoBattle,
    val team: TeamlyticsPreview?,
    val replay: ReplayAnalytics?,
    val warnings: List<String>,
    val checked: Boolean,
    val reviewed: Boolean = false,
    val saved: Boolean = false,
    val nicknames: Map<String, String> = emptyMap(),
) {
    /** The battle as read, completed with the [nicknames] */
    val completedBattle: VideoBattle = battle.withNicknames(nicknames)

    /** The nicknames the user may tell the species of. Not once reviewed: the replay is no longer made from the battle */
    val nicknamesToTell get() =
        if (saved || reviewed) emptyList() else battle.unknownNicknames.filter { it.candidates.isNotEmpty() }

    /** The species ids a nickname may be, without those told for the others */
    fun candidates(nickname: VideoUnknownNickname) =
        nickname.candidates - nicknames.filterKeys { it != nickname.nickname }.values.toSet()

    /** What the replay misses to be saved, null when nothing */
    val missing: String? get() = if (replay == null) "Choose the team this battle was played with" else replay.missingInManualReplay()

    /** Whether it can be saved without being looked at */
    val isReady get() = missing == null && (warnings.isEmpty() || reviewed)
}

internal const val AMBIGUOUS_SIDE_WARNING = "Both players' teams look like yours: check which one you are"

/** @param errors the message of each team that couldn't be saved */
data class VideoImportSaveResult(val saved: Int, val alreadyThere: Int, val teamIds: Set<Uuid>, val errors: List<String>)

/**
 * The import of the battles of a video, kept while the user goes elsewhere in the app: reading a video takes a few
 * minutes. Only one at a time. Nothing is kept once the app is closed, the video included
 */
class VideoImportSession(
    private val recorder: VideoRecorder?,
    private val pokedexRepository: PokedexRepository,
    private val teamlyticsRepository: TeamlyticsRepository,
    private val addReplaysToTeamUseCase: AddReplaysToTeamUseCase,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val clock: Clock = Clock.System,
) {
    val isAvailable get() = recorder != null

    private val _state = MutableStateFlow<VideoImportState>(VideoImportState.Idle)
    val state: StateFlow<VideoImportState> = _state.asStateFlow()

    private var job: Job? = null

    /** the names of the battles being imported, to remap them to another team */
    private var names = VideoBattleNames()
    private var videoKey = ""

    /**
     * Reads the video, unless one is being read
     *
     * @param preferredTeamId the team chosen among those looking as much like the one of a battle
     */
    fun start(video: PlatformFile, preferredTeamId: Uuid?) {
        val recorder = recorder ?: return
        val videoName = video.name
        start(videoName, videoSize = { video.size() }, preferredTeamId) { names, onProgress ->
            recorder.read(video, names, onProgress)
        }
    }

    internal fun start(
        videoName: String,
        videoSize: () -> Long,
        preferredTeamId: Uuid?,
        read: suspend (VideoRecorderNames, (VideoReadProgress) -> Unit) -> List<VideoBattle>,
    ) {
        if (_state.value is VideoImportState.Reading) return
        _state.value = VideoImportState.Reading(videoName, null)
        job = scope.launch {
            try {
                val pokedex = pokedexRepository.getPokedex().fold(ifLeft = { error(it.message) }, ifRight = { it })
                names = pokedex.videoBattleNames()
                // the same key each time the video is read, for its battles not to be added twice
                videoKey = "$videoName:${videoSize()}".hashCode().toUInt().toString(16)
                val battles = read(pokedex.videoRecorderNames()) { progress ->
                    _state.update { state ->
                        if (state is VideoImportState.Reading) state.copy(progress = progress) else state
                    }
                }
                val teams = teamlyticsRepository.listPreviews()
                val imported = battles.map { battle ->
                    val side = battle.matchingSide(teams, names, preferredTeamId)
                    val imported = imported(side.battle, side.team)
                    if (!side.ambiguous) imported
                    // left out until the user tells who they are
                    else imported.copy(checked = false, warnings = listOf(AMBIGUOUS_SIDE_WARNING) + imported.warnings)
                }
                // not once cancelled
                ensureActive()
                _state.value = VideoImportState.Read(videoName, imported, teams)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                _state.value = VideoImportState.Failed(videoName, e.message ?: "The video couldn't be read")
            }
        }
    }

    /** Stops reading the video */
    fun cancel() {
        job?.cancel()
        job = null
        _state.value = VideoImportState.Idle
    }

    /** Forgets the battles read, to read another video */
    fun clear() {
        if (_state.value !is VideoImportState.Reading) _state.value = VideoImportState.Idle
    }

    private suspend fun imported(
        battle: VideoBattle,
        team: TeamlyticsPreview?,
        nicknames: Map<String, String> = emptyMap(),
    ): ImportedVideoBattle {
        val completed = battle.withNicknames(nicknames)
        val replay = team?.let { teamlyticsRepository.get(it.id).getOrNull() }?.let {
            completed.toReplay(it, names, battle.replayReference(videoKey), clock.now().epochSeconds)
        }
        // the battles of another team are left out until the user chooses it
        return ImportedVideoBattle(
            battle = battle,
            team = team,
            replay = replay?.replay,
            warnings = replay?.warnings ?: completed.warnings,
            checked = replay != null,
            nicknames = nicknames,
        )
    }

    private fun updateBattle(index: Int, change: (ImportedVideoBattle) -> ImportedVideoBattle) {
        _state.update { state ->
            if (state !is VideoImportState.Read || index !in state.battles.indices) return@update state
            state.copy(battles = state.battles.toMutableList().also { it[index] = change(it[index]) })
        }
    }

    fun setChecked(index: Int, checked: Boolean) = updateBattle(index) { it.copy(checked = checked) }

    /** Saves the battle in another team: its replay is made again for it, what was changed in it being lost */
    suspend fun setTeam(index: Int, teamId: Uuid) {
        val state = _state.value as? VideoImportState.Read ?: return
        val battle = state.battles.getOrNull(index) ?: return
        val team = state.teams.find { it.id == teamId } ?: return
        val imported = imported(battle.battle, team, battle.nicknames)
        updateBattle(index) { imported.copy(checked = imported.replay != null) }
    }

    /**
     * Tells the species of a nickname of the opponent the battle doesn't tell, for this battle only: another player may
     * give it to another Pokémon. The replay is made again with it
     *
     * @param speciesId null when the user doesn't know it
     */
    suspend fun setNickname(index: Int, nickname: String, speciesId: String?) {
        val state = _state.value as? VideoImportState.Read ?: return
        val current = state.battles.getOrNull(index) ?: return
        if (current.nicknamesToTell.none { it.nickname == nickname }) return
        val nicknames = if (speciesId == null) current.nicknames - nickname else current.nicknames + (nickname to speciesId)
        val imported = imported(current.battle, current.team, nicknames)
        updateBattle(index) {
            imported.copy(
                checked = it.checked,
                warnings = listOf(AMBIGUOUS_SIDE_WARNING).filter(it.warnings::contains) + imported.warnings,
            )
        }
    }

    /**
     * Tells which player of a battle watched in spectator mode the user is. For the other one than now, its replay is made
     * again, in the team of the app that looks like theirs if there is one, what was changed in it being lost
     */
    suspend fun setPlayer(index: Int, other: Boolean) {
        val state = _state.value as? VideoImportState.Read ?: return
        val current = state.battles.getOrNull(index) ?: return
        val otherSide = current.battle.otherSide ?: return
        if (!other) {
            if (AMBIGUOUS_SIDE_WARNING in current.warnings) updateBattle(index) {
                it.copy(checked = it.replay != null, warnings = it.warnings - AMBIGUOUS_SIDE_WARNING)
            }
            return
        }
        val battle = otherSide.withOtherSide(current.battle.withOtherSide(null))
        val imported = imported(battle, battle.matchingTeam(state.teams, names, current.team?.id))
        updateBattle(index) { imported }
    }

    /** The replay of the battle, as the user reviewed it */
    fun updateReplay(index: Int, replay: ReplayAnalytics) =
        updateBattle(index) { it.copy(replay = replay, reviewed = true, checked = true) }

    /**
     * Saves the checked battles in their teams, those already there being left out. A battle missing something isn't
     * saved: the screen tells which one before saving
     */
    suspend fun save(): VideoImportSaveResult {
        val state = _state.value as? VideoImportState.Read ?: return VideoImportSaveResult(0, 0, emptySet(), emptyList())
        val toSave = state.battles.withIndex().filter { (_, it) -> it.checked && !it.saved && it.missing == null }
        var saved = 0
        var alreadyThere = 0
        val errors = mutableListOf<String>()
        val savedIndexes = mutableSetOf<Int>()
        val teamIds = mutableSetOf<Uuid>()
        for ((team, battles) in toSave.groupBy { it.value.team!! }) {
            val replays = battles.mapNotNull { it.value.replay }
            addReplaysToTeamUseCase.add(team.id, replays).fold(
                ifLeft = { errors.add("${team.name}: ${it.message}") },
                ifRight = { added ->
                    saved += added
                    alreadyThere += replays.size - added
                    teamIds.add(team.id)
                    savedIndexes.addAll(battles.map { it.index })
                },
            )
        }
        _state.update { current ->
            if (current !is VideoImportState.Read) return@update current
            current.copy(battles = current.battles.mapIndexed { index, battle ->
                if (index in savedIndexes) battle.copy(saved = true, checked = false) else battle
            })
        }
        return VideoImportSaveResult(saved, alreadyThere, teamIds, errors)
    }
}
