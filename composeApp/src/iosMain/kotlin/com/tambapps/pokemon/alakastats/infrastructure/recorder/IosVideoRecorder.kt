package com.tambapps.pokemon.alakastats.infrastructure.recorder

import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattle
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleEvent
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleSide
import com.tambapps.pokemon.alakastats.domain.recorder.VideoReadProgress
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorder
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorderNames
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRevealedPokemon
import com.tambapps.pokemon.alakastats.domain.recorder.VideoStanding
import com.tambapps.pokemon.alakastats.domain.recorder.VideoTeamMember
import com.tambapps.pokemon.alakastats.recorder.AppleBattleVideo
import com.tambapps.pokemon.alakastats.recorder.BattleAnalyzer
import com.tambapps.pokemon.alakastats.recorder.BattleEvent
import com.tambapps.pokemon.alakastats.recorder.RecordedBattle
import com.tambapps.pokemon.alakastats.recorder.RecorderDex
import com.tambapps.pokemon.alakastats.recorder.Side
import com.tambapps.pokemon.alakastats.recorder.SpriteMatcher
import alakastats.composeapp.generated.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.tambapps.pokemon.alakastats.recorder.Standing
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.path
import io.github.vinceglb.filekit.startAccessingSecurityScopedResource
import io.github.vinceglb.filekit.stopAccessingSecurityScopedResource

/** Reads the video with AVFoundation and its text with Vision, see the recorder module */
class IosVideoRecorder : VideoRecorder {

    // made once: each sprite is prepared at several sizes
    private var sprites: SpriteMatcher? = null

    /** to recognize the opponent's team preview: the sprites of the Champions Pokédex (recorder_sprite_templates.py) */
    private suspend fun sprites(): SpriteMatcher = sprites ?: withContext(Dispatchers.Default) {
        SpriteMatcher(SpriteMatcher.templates(Res.readBytes("files/recorder/sprites.bin")))
    }.also { sprites = it }

    override suspend fun read(
        video: PlatformFile,
        names: VideoRecorderNames,
        onProgress: (VideoReadProgress) -> Unit,
    ): List<VideoBattle> {
        // a file picked out of the app's sandbox
        val accessing = video.startAccessingSecurityScopedResource()
        try {
            val battleVideo = AppleBattleVideo(video.path)
            try {
                val duration = battleVideo.durationSeconds
                onProgress(VideoReadProgress(0.0, duration))
                val frames = battleVideo.transcribe { seconds -> onProgress(VideoReadProgress(seconds, duration)) }
                return BattleAnalyzer(names.toRecorderDex(), sprites()).analyze(frames, battleVideo)
                    .map { it.toVideoBattle() }
            } finally {
                battleVideo.close()
            }
        } finally {
            if (accessing) video.stopAccessingSecurityScopedResource()
        }
    }
}

private fun VideoRecorderNames.toRecorderDex(): RecorderDex {
    fun List<Pair<String, String>>.named() = map { (id, name) -> RecorderDex.Named(id, name) }
    return RecorderDex(
        species = species.named(), items = items.named(), abilities = abilities.named(), moves = moves.named(),
        learnsets = learnsets, speciesAbilities = speciesAbilities, megaStones = megaStones,
        foreignSpecies = foreignSpecies.named(),
    )
}

private fun Side.toVideoSide() = when (this) {
    Side.PLAYER -> VideoBattleSide.PLAYER
    Side.OPPONENT -> VideoBattleSide.OPPONENT
}

private fun BattleEvent.Kind.toVideoKind() = when (this) {
    BattleEvent.Kind.MOVE -> VideoBattleEvent.Kind.MOVE
    BattleEvent.Kind.FAINT -> VideoBattleEvent.Kind.FAINT
    BattleEvent.Kind.MEGA -> VideoBattleEvent.Kind.MEGA
    BattleEvent.Kind.SWITCH_IN -> VideoBattleEvent.Kind.SWITCH_IN
    BattleEvent.Kind.ABILITY -> VideoBattleEvent.Kind.ABILITY
    BattleEvent.Kind.ITEM -> VideoBattleEvent.Kind.ITEM
    BattleEvent.Kind.LOST -> VideoBattleEvent.Kind.LOST
}

private fun RecordedBattle.toVideoBattle(): VideoBattle = VideoBattle(
    startSeconds = startSeconds,
    endSeconds = endSeconds,
    format = format,
    playerName = player.name,
    playerTeam = player.team.map { VideoTeamMember(it.speciesId, it.itemId) },
    playerPicks = player.picks,
    playerLeads = player.leads,
    opponentName = opponent.name,
    opponentRevealed = opponent.revealed.map {
        VideoRevealedPokemon(it.speciesId, it.abilityIds, it.itemIds, it.megaEvolved, it.fainted)
    },
    opponentLeads = opponent.leads,
    opponentPreviewImages = opponent.previewImages,
    opponentPreview = opponent.preview,
    winner = winner?.toVideoSide(),
    events = events.map { VideoBattleEvent(it.seconds, it.kind.toVideoKind(), it.side?.toVideoSide(), it.speciesId, it.detail) },
    warnings = warnings,
    playerStandingBefore = player.standingBefore?.toVideoStanding(),
    playerStandingAfter = player.standingAfter?.toVideoStanding(),
    opponentStandingBefore = opponent.standingBefore?.toVideoStanding(),
    endReason = endReason,
    otherSide = otherSide?.toVideoBattle(),
)

private fun Standing.toVideoStanding() = VideoStanding(rank, level, rating, position)
