package com.tambapps.pokemon.alakastats.recorder

import kotlinx.serialization.Serializable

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
    /** how the battle ended when the game tells it, e.g. "forfait" for "Le combat se termine par un forfait." */
    val endReason: String? = null,
    /** whether it was watched in spectator mode: the [player] is then the one on the left, maybe not the one who matters */
    val spectated: Boolean = false,
    /** for a spectated battle, the same one with the player on the right as the [player] */
    val otherSide: RecordedBattle? = null,
)

@Serializable
enum class Side { PLAYER, OPPONENT }

/**
 * Where a player stands in ranked battles, e.g. Rang Master Ball, Niveau 2, Cote : 1 875,016
 *
 * @property rank e.g. "Master Ball"
 * @property rating the "cote", e.g. 1875.016
 * @property position the "classement", only told to the player after the battle
 */
@Serializable
data class Standing(
    val rank: String?,
    val level: Int?,
    val rating: Double?,
    val position: Int? = null,
)

@Serializable
data class PlayerSide(
    val name: String?,
    val team: List<TeamMember>,
    /** the ids of the species brought, the leads first */
    val picks: List<String>,
    val leads: List<String>,
    /** in ranked battles, shown on the screen before the battle (the "VS" one) */
    val standingBefore: Standing? = null,
    /** in ranked battles, shown after the battle, with the position */
    val standingAfter: Standing? = null,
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
    val previewImages: List<@Serializable(Base64Serializer::class) ByteArray> = emptyList(),
    /** in ranked battles, shown on the screen before the battle (the "VS" one) */
    val standingBefore: Standing? = null,
    /**
     * the ids of the species of the 6 Pokémon of the team preview, recognized from their sprites, or deduced from those
     * seen in battle: null for one not known
     */
    val preview: List<String?> = emptyList(),
    /** those of its Pokémon seen in battle whose species couldn't be deduced */
    val unknownNicknames: List<UnknownNickname> = emptyList(),
)

/**
 * A nickname whose species the battle doesn't tell
 *
 * @property nickname as in the [BattleEvent]s
 * @property candidates the ids of the species it may be, those that nothing in the battle rules out. Empty when nothing
 * narrows them
 * @property lead whether it was sent out first
 * @property warnings those of the battle that are no longer true once its species is known. One that several nicknames
 * have is so once all of them are
 */
@Serializable
data class UnknownNickname(
    val nickname: String,
    val candidates: List<String>,
    val lead: Boolean,
    val warnings: List<String>,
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
    /**
     * the name the opponent gave the Pokémon, as read (folded), when it has one: its species is then deduced, e.g. from
     * the team preview and the moves it used, and null when it can't be
     */
    val nickname: String? = null,
) {
    @Serializable
    enum class Kind { MOVE, FAINT, MEGA, SWITCH_IN, ABILITY, ITEM, LOST }
}
