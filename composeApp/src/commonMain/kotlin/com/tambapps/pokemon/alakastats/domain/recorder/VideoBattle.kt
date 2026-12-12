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
)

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
