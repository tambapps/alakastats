package com.tambapps.pokemon.alakastats.domain.recorder

/**
 * A battle found in a video of Pokémon Champions, as read on it. The ids are the Pokédex's (e.g. `incineroar`,
 * `life-orb`, `fake-out`)
 *
 * @property format as shown by the game, e.g. "Combat privé"
 * @property playerPicks the ids of the species the player brought, the leads first
 * @property opponentName the game may show "Dresseur" instead of the name
 * @property opponentRevealed the Pokémon of the opponent seen in battle, in the order they were first seen
 * @property opponentPreviewImages the 6 Pokémon of the opponent's team preview, as PNGs: the game doesn't name them
 * @property warnings what may be wrong in what was read
 * @property playerStandingBefore in ranked battles, shown before the battle
 * @property playerStandingAfter in ranked battles, shown after the battle, with the position
 * @property endReason how the battle ended when the game tells it, e.g. "forfait"
 * @property opponentPreview the species ids of the 6 Pokémon of the opponent's team preview, recognized from their
 * sprites or deduced from those seen in battle: null for one not known
 * @property otherSide for a battle watched in spectator mode, the same battle with its opponent as the player: the user
 * may be any of them. The player's items are then only those revealed in battle. Null for a battle played
 */
class VideoBattle(
    val startSeconds: Double,
    val endSeconds: Double,
    val format: String?,
    val playerName: String?,
    val playerTeam: List<VideoTeamMember>,
    val playerPicks: List<String>,
    val playerLeads: List<String>,
    val opponentName: String?,
    val opponentRevealed: List<VideoRevealedPokemon>,
    val opponentLeads: List<String>,
    val opponentPreviewImages: List<ByteArray>,
    val winner: VideoBattleSide?,
    val events: List<VideoBattleEvent>,
    val warnings: List<String>,
    val playerStandingBefore: VideoStanding? = null,
    val playerStandingAfter: VideoStanding? = null,
    val opponentStandingBefore: VideoStanding? = null,
    val endReason: String? = null,
    val opponentPreview: List<String?> = emptyList(),
    val otherSide: VideoBattle? = null,
) {
    fun withOtherSide(otherSide: VideoBattle?) = VideoBattle(
        startSeconds, endSeconds, format, playerName, playerTeam, playerPicks, playerLeads, opponentName, opponentRevealed,
        opponentLeads, opponentPreviewImages, winner, events, warnings, playerStandingBefore, playerStandingAfter,
        opponentStandingBefore, endReason, opponentPreview, otherSide,
    )
}

/**
 * Where a player stands in ranked battles, e.g. Rang Master Ball, Niveau 2, Cote : 1 875,016
 *
 * @property rank e.g. "Master Ball"
 * @property rating e.g. 1875.016
 * @property position only told to the player after the battle
 */
data class VideoStanding(val rank: String?, val level: Int?, val rating: Double?, val position: Int? = null)

/** A Pokémon of the player's team preview */
data class VideoTeamMember(val speciesId: String, val itemId: String?)

data class VideoRevealedPokemon(
    val speciesId: String,
    val abilityIds: List<String>,
    val itemIds: List<String>,
    val megaEvolved: Boolean,
    val fainted: Boolean,
)

enum class VideoBattleSide { PLAYER, OPPONENT }

/**
 * @property detail the id of the move, ability or item, or the name of the trainer who lost
 */
data class VideoBattleEvent(
    val seconds: Double,
    val kind: Kind,
    val side: VideoBattleSide?,
    val speciesId: String?,
    val detail: String?,
) {
    enum class Kind { MOVE, FAINT, MEGA, SWITCH_IN, ABILITY, ITEM, LOST }
}
