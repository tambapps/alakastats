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
 * @property unknownNicknames the opponent's Pokémon seen in battle whose species couldn't be deduced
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
    val unknownNicknames: List<VideoUnknownNickname> = emptyList(),
) {
    private fun copy(
        opponentRevealed: List<VideoRevealedPokemon> = this.opponentRevealed,
        opponentLeads: List<String> = this.opponentLeads,
        events: List<VideoBattleEvent> = this.events,
        warnings: List<String> = this.warnings,
        otherSide: VideoBattle? = this.otherSide,
        unknownNicknames: List<VideoUnknownNickname> = this.unknownNicknames,
    ) = VideoBattle(
        startSeconds, endSeconds, format, playerName, playerTeam, playerPicks, playerLeads, opponentName, opponentRevealed,
        opponentLeads, opponentPreviewImages, winner, events, warnings, playerStandingBefore, playerStandingAfter,
        opponentStandingBefore, endReason, opponentPreview, otherSide, unknownNicknames,
    )

    fun withOtherSide(otherSide: VideoBattle?) = copy(otherSide = otherSide)

    /**
     * The battle once the user told the species of some of its [unknownNicknames]: what these Pokémon did is theirs, and
     * the warnings about them are gone
     *
     * @param species the species id by nickname
     */
    fun withNicknames(species: Map<String, String>): VideoBattle {
        val (told, unknown) = unknownNicknames.partition { it.nickname in species }
        if (told.isEmpty()) return this
        val events = events.map { event ->
            val id = event.nickname?.takeIf { event.side == VideoBattleSide.OPPONENT && event.speciesId == null }?.let(species::get)
            if (id != null) event.copy(speciesId = id) else event
        }
        val revealed = opponentRevealed.associateByTo(linkedMapOf()) { it.speciesId }
        val leads = opponentLeads.toMutableList()
        for (nickname in told) {
            val id = species.getValue(nickname.nickname)
            val its = events.filter { it.side == VideoBattleSide.OPPONENT && it.speciesId == id }
            fun details(kind: VideoBattleEvent.Kind) = its.filter { it.kind == kind }.mapNotNull { it.detail }
            // it may already be there, e.g. seen in battle by its place in the team preview
            val seen = revealed[id]
            revealed[id] = VideoRevealedPokemon(
                speciesId = id,
                abilityIds = (seen?.abilityIds.orEmpty() + details(VideoBattleEvent.Kind.ABILITY)).distinct(),
                itemIds = (seen?.itemIds.orEmpty() + details(VideoBattleEvent.Kind.ITEM)).distinct(),
                megaEvolved = seen?.megaEvolved == true || its.any { it.kind == VideoBattleEvent.Kind.MEGA },
                fainted = seen?.fainted == true || its.any { it.kind == VideoBattleEvent.Kind.FAINT },
            )
            if (nickname.lead && leads.size < 2 && id !in leads) leads.add(id)
        }
        val solved = told.flatMap { it.warnings } - unknown.flatMap { it.warnings }.toSet()
        return copy(
            opponentRevealed = revealed.values.toList(),
            opponentLeads = leads,
            events = events,
            warnings = warnings - solved.toSet(),
            unknownNicknames = unknown,
        )
    }
}

/**
 * A nickname of a Pokémon of the opponent whose species the battle doesn't tell
 *
 * @property nickname as read, in lowercase
 * @property candidates the ids of the species it may be, those that nothing in the battle rules out. Empty when nothing
 * narrows them
 * @property lead whether it was sent out first
 * @property warnings those of the battle that are no longer true once its species is known. One that several nicknames
 * have is so once all of them are
 */
data class VideoUnknownNickname(
    val nickname: String,
    val candidates: List<String>,
    val lead: Boolean,
    val warnings: List<String>,
)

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
 * @property nickname the name given to the Pokémon, when it has one: the species is null when it couldn't be deduced
 */
data class VideoBattleEvent(
    val seconds: Double,
    val kind: Kind,
    val side: VideoBattleSide?,
    val speciesId: String?,
    val detail: String?,
    val nickname: String? = null,
) {
    enum class Kind { MOVE, FAINT, MEGA, SWITCH_IN, ABILITY, ITEM, LOST }
}
