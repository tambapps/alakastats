package com.tambapps.pokemon.alakastats.infrastructure.recorder

import alakastats.composeapp.generated.resources.Res
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattle
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleEvent
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleSide
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorderNames
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRevealedPokemon
import com.tambapps.pokemon.alakastats.domain.recorder.VideoStanding
import com.tambapps.pokemon.alakastats.domain.recorder.VideoTeamMember
import com.tambapps.pokemon.alakastats.domain.recorder.VideoUnknownNickname
import com.tambapps.pokemon.alakastats.recorder.BattleEvent
import com.tambapps.pokemon.alakastats.recorder.RecordedBattle
import com.tambapps.pokemon.alakastats.recorder.RecorderDex
import com.tambapps.pokemon.alakastats.recorder.RecorderNames
import com.tambapps.pokemon.alakastats.recorder.Side
import com.tambapps.pokemon.alakastats.recorder.Standing

/** To recognize the opponent's team preview: the sprites of the Champions Pokédex (recorder_sprite_templates.py) */
internal suspend fun readRecorderSprites(): ByteArray = Res.readBytes("files/recorder/sprites.bin")

internal fun VideoRecorderNames.toRecorderNames(): RecorderNames {
    fun List<Pair<String, String>>.named() = map { (id, name) -> RecorderDex.Named(id, name) }
    return RecorderNames(
        species = species.named(), items = items.named(), abilities = abilities.named(), moves = moves.named(),
        learnsets = learnsets, speciesAbilities = speciesAbilities, megaStones = megaStones,
        foreignSpecies = foreignSpecies.named(), speciesTypes = speciesTypes,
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

internal fun RecordedBattle.toVideoBattle(): VideoBattle = VideoBattle(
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
    events = events.map {
        VideoBattleEvent(it.seconds, it.kind.toVideoKind(), it.side?.toVideoSide(), it.speciesId, it.detail, it.nickname)
    },
    warnings = warnings,
    playerStandingBefore = player.standingBefore?.toVideoStanding(),
    playerStandingAfter = player.standingAfter?.toVideoStanding(),
    opponentStandingBefore = opponent.standingBefore?.toVideoStanding(),
    endReason = endReason,
    otherSide = otherSide?.toVideoBattle(),
    unknownNicknames = opponent.unknownNicknames.map { VideoUnknownNickname(it.nickname, it.candidates, it.lead, it.warnings) },
)

private fun Standing.toVideoStanding() = VideoStanding(rank, level, rating, position)
