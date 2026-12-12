package com.tambapps.pokemon.alakastats.recorder

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** A battle found in a video */
@Serializable
data class RecordedBattle(
    val startSeconds: Double,
    val endSeconds: Double,
    /** e.g. "Combat privé" */
    val format: String?,
    val player: PlayerSide,
    val opponent: OpponentSide,
    val winner: Side?,
    val winnerSource: String?,
    val events: List<BattleEvent>,
    /** what may be wrong in the sheet */
    val warnings: List<String>,
)

@Serializable
enum class Side { PLAYER, OPPONENT }

@Serializable
data class PlayerSide(
    val name: String?,
    val team: List<TeamMember>,
    /** the ids of the species brought, the leads first */
    val picks: List<String>,
    val leads: List<String>,
)

@Serializable
data class TeamMember(
    val speciesId: String,
    val species: String,
    val itemId: String?,
    val item: String?,
    val picked: Boolean,
    val lead: Boolean,
)

@Serializable
data class OpponentSide(
    /** the game may show "Dresseur" instead of the name */
    val name: String?,
    /** the Pokémon seen in battle, in the order they were first seen */
    val revealed: List<RevealedPokemon>,
    /** the ids of the species of the leads */
    val leads: List<String>,
    /** the 6 Pokémon of the team preview, as PNGs: the game doesn't show their names */
    @Transient val previewImages: List<ByteArray> = emptyList(),
)

@Serializable
data class RevealedPokemon(
    val speciesId: String,
    val species: String,
    val firstSeenSeconds: Double,
    val abilityIds: List<String>,
    val itemIds: List<String>,
    val megaEvolved: Boolean,
    val fainted: Boolean,
)

@Serializable
data class BattleEvent(
    val seconds: Double,
    val kind: Kind,
    val side: Side?,
    val speciesId: String?,
    /** the id of the move, ability or item, or the name of the trainer who lost */
    val detail: String?,
    /** the message read */
    val text: String,
) {
    @Serializable
    enum class Kind { MOVE, FAINT, MEGA, SWITCH_IN, ABILITY, ITEM, LOST }
}
