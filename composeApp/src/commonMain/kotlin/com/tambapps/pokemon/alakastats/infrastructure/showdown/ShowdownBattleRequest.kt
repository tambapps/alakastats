package com.tambapps.pokemon.alakastats.infrastructure.showdown

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * What Showdown asks the player to choose, from a `|request|JSON` line: see the "Choice requests" of Showdown's
 * sim/SIM-PROTOCOL.md, built by `Battle.getRequests` and `Pokemon.getMoveRequestData` of its sim
 *
 * @property rqid the id of the request, sent back with the choice for an undo not to apply it to the next request
 * @property maxChosenTeamSize at team preview, how many Pokémon to bring (4 in VGC), null for the whole team
 * @property forceSwitch in a [BattleRequest.Kind.FORCE_SWITCH], for each active slot, whether a Pokémon must be sent
 * in it (after a KO, a U-turn...)
 * @property active in a [BattleRequest.Kind.MOVE], what each active slot can do
 * @property noCancel whether the choice can't be undone
 */
data class BattleRequest(
    val kind: Kind,
    val rqid: Int?,
    val side: RequestSide,
    val maxChosenTeamSize: Int? = null,
    val forceSwitch: List<Boolean> = emptyList(),
    val active: List<ActiveRequest> = emptyList(),
    val noCancel: Boolean = false,
) {
    enum class Kind { TEAM_PREVIEW, MOVE, FORCE_SWITCH, WAIT }

    /** The number of active slots: 2 in doubles */
    val activeCount: Int get() = maxOf(active.size, forceSwitch.size, 1)

    /** How many Pokémon to bring at team preview */
    val teamSize: Int get() = maxChosenTeamSize?.coerceAtMost(side.pokemon.size) ?: side.pokemon.size

    /**
     * The Pokémon the player brought, sent out or not: once team preview is over, Showdown's requests only have them.
     * Null before
     */
    val brought: List<RequestPokemon>? get() = side.pokemon.takeIf { kind != Kind.TEAM_PREVIEW }
}

/** The player's side of a request: their name, `p1` or `p2`, and their team, the active Pokémon first by slot */
data class RequestSide(val name: String, val id: String, val pokemon: List<RequestPokemon>)

/**
 * A Pokémon of the player's team
 * @property ident e.g. `p1: Incineroar`, its nickname after the side
 * @property details e.g. `Incineroar, L50, M`
 * @property condition e.g. `120/202 par`, `0 fnt`
 * @property commanding whether it's a Tatsugiri in a Dondozo, which can't act
 * @property reviving whether it used Revival Blessing: its forced "switch" picks the fainted Pokémon to revive
 * @property speed its Speed stat, without boosts, as Showdown computed it (that of its Mega once mega evolved)
 * @property stats its stats but HP, without boosts, as Showdown computed them, by stat id (atk, def, spa, spd, spe)
 */
data class RequestPokemon(
    val ident: String,
    val details: String,
    val condition: String,
    val isActive: Boolean,
    val item: String = "",
    val ability: String = "",
    val moves: List<String> = emptyList(),
    val commanding: Boolean = false,
    val reviving: Boolean = false,
    val speed: Int? = null,
    val stats: Map<String, Int> = emptyMap(),
) {
    /** Its max HP, from its condition, null when fainted */
    val maxHp: Int? get() = condition.substringBefore(' ').substringAfter('/', "").toIntOrNull()
    /** Its current HP, from its condition */
    val currentHp: Int get() = if (isFainted) 0 else condition.substringBefore(' ').substringBefore('/').toIntOrNull() ?: 0
    val name: String get() = ident.substringAfter(": ")
    val species: String get() = details.substringBefore(',').trim()
    val isFainted: Boolean get() = condition.endsWith(" fnt") || condition.startsWith("0 ") || condition == "0"
    /** e.g. 120/202, empty when fainted */
    val hp: String get() = if (isFainted) "" else condition.substringBefore(' ')
    /** e.g. par, empty when healthy */
    val status: String get() = condition.substringAfter(' ', "").takeIf { it != "fnt" }.orEmpty()
}

/**
 * What an active Pokémon can do
 * @property trapped whether it can't switch out
 */
data class ActiveRequest(
    val moves: List<RequestMove>,
    val trapped: Boolean = false,
    val megaEvolution: MegaEvolution? = null,
)

/**
 * A move an active Pokémon can use
 * @property target the move's target type, e.g. `normal`, `allAdjacentFoes`; null for a locked move (Outrage...)
 */
data class RequestMove(
    val name: String,
    val id: String,
    val pp: Int?,
    val maxPp: Int?,
    val target: String?,
    val disabled: Boolean,
)

/** How a Pokémon mega evolves, as its choice says it */
enum class MegaEvolution(internal val event: String) { MEGA("mega"), MEGA_X("megax"), MEGA_Y("megay") }

/**
 * The request of a `|request|JSON` line, null for another line or one without a request (Showdown sends an empty
 * one at the end of a battle)
 */
fun parseBattleRequest(line: String): BattleRequest? {
    if (!line.startsWith("|request|")) return null
    val request = runCatching { Json.parseToJsonElement(line.removePrefix("|request|")) }.getOrNull() as? JsonObject
        ?: return null
    val sideJson = request["side"] as? JsonObject ?: return null
    val side = RequestSide(
        name = sideJson.string("name").orEmpty(),
        id = sideJson.string("id").orEmpty(),
        pokemon = (sideJson["pokemon"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.toRequestPokemon() },
    )
    val rqid = (request["rqid"] as? JsonPrimitive)?.intOrNull
    val noCancel = request.boolean("noCancel")
    return when {
        request.boolean("teamPreview") -> BattleRequest(
            BattleRequest.Kind.TEAM_PREVIEW, rqid, side,
            maxChosenTeamSize = (request["maxChosenTeamSize"] as? JsonPrimitive)?.intOrNull,
            noCancel = noCancel,
        )
        request["forceSwitch"] is JsonArray -> BattleRequest(
            BattleRequest.Kind.FORCE_SWITCH, rqid, side,
            forceSwitch = (request["forceSwitch"] as JsonArray).map { (it as? JsonPrimitive)?.booleanOrNull == true },
            noCancel = noCancel,
        )
        request["active"] is JsonArray -> BattleRequest(
            BattleRequest.Kind.MOVE, rqid, side,
            active = (request["active"] as JsonArray).map { (it as? JsonObject)?.toActiveRequest() ?: ActiveRequest(emptyList()) },
            noCancel = noCancel,
        )
        else -> BattleRequest(BattleRequest.Kind.WAIT, rqid, side, noCancel = noCancel)
    }
}

private fun JsonObject.toRequestPokemon() = RequestPokemon(
    ident = string("ident").orEmpty(),
    details = string("details").orEmpty(),
    condition = string("condition").orEmpty(),
    isActive = boolean("active"),
    item = string("item").orEmpty(),
    ability = string("ability") ?: string("baseAbility").orEmpty(),
    moves = (this["moves"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
    commanding = boolean("commanding"),
    reviving = boolean("reviving"),
    speed = ((this["stats"] as? JsonObject)?.get("spe") as? JsonPrimitive)?.intOrNull,
    stats = (this["stats"] as? JsonObject).orEmpty().mapNotNull { (stat, value) ->
        (value as? JsonPrimitive)?.intOrNull?.let { stat to it }
    }.toMap(),
)

private fun JsonObject.toActiveRequest() = ActiveRequest(
    moves = (this["moves"] as? JsonArray).orEmpty().mapNotNull { element ->
        val move = element as? JsonObject ?: return@mapNotNull null
        RequestMove(
            name = move.string("move").orEmpty(),
            id = move.string("id").orEmpty(),
            pp = (move["pp"] as? JsonPrimitive)?.intOrNull,
            maxPp = (move["maxpp"] as? JsonPrimitive)?.intOrNull,
            target = move.string("target"),
            // true, or the reason as a string for some effects
            disabled = move["disabled"].isTruthy(),
        )
    },
    trapped = boolean("trapped"),
    megaEvolution = when {
        boolean("canMegaEvo") -> MegaEvolution.MEGA
        boolean("canMegaEvoX") -> MegaEvolution.MEGA_X
        boolean("canMegaEvoY") -> MegaEvolution.MEGA_Y
        else -> null
    },
)

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
private fun JsonObject.boolean(key: String): Boolean = this[key].isTruthy()
private fun JsonElement?.isTruthy(): Boolean {
    val primitive = this as? JsonPrimitive ?: return false
    if (primitive.isString) return primitive.content.isNotEmpty()
    return primitive.booleanOrNull ?: (primitive.intOrNull?.let { it != 0 } ?: false)
}

/** What one active slot does */
sealed interface BattleChoice {
    /**
     * @param moveSlot the move's 1-based index in the request
     * @param target the target's slot as Showdown numbers them: 1 and 2 for the foes, -1 and -2 for the player's side
     */
    data class Move(val moveSlot: Int, val target: Int? = null, val megaEvolution: MegaEvolution? = null) : BattleChoice

    /** @param pokemonSlot the 1-based index in the team of the request of the Pokémon to send in */
    data class Switch(val pokemonSlot: Int) : BattleChoice

    /** For a slot that has nothing to do: fainted, commanding, or no Pokémon left to send in */
    data object Pass : BattleChoice
}

fun BattleChoice.toShowdown(): String = when (this) {
    is BattleChoice.Move -> buildString {
        append("move ").append(moveSlot)
        if (target != null && target != 0) append(' ').append(target)
        if (megaEvolution != null) append(' ').append(megaEvolution.event)
    }
    is BattleChoice.Switch -> "switch $pokemonSlot"
    BattleChoice.Pass -> "pass"
}

/** The choice of a turn, one per active slot, e.g. `move 1 2 mega, switch 3` */
fun turnChoice(choices: List<BattleChoice>): String = choices.joinToString(", ") { it.toShowdown() }

/**
 * The choice of team preview: the 1-based slots of the Pokémon brought, the leads first, e.g. `team 3142`. Showdown
 * needs commas from the tenth Pokémon on
 */
fun teamChoice(order: List<Int>): String =
    "team " + if (order.any { it >= 10 }) order.joinToString(",") else order.joinToString("")

/** What to send to the battle's room to choose: the request's id makes sure it's not applied to another request */
fun chooseCommand(choice: String, rqid: Int?): String = "/choose $choice" + (rqid?.let { "|$it" } ?: "")

/**
 * An `|error|` of a battle's room
 * @property message what to tell the player
 */
data class BattleError(val kind: Kind, val message: String) {
    enum class Kind {
        /** Showdown refused the choice, which is to make again */
        CHOICE_REFUSED,
        /** The choice made before stands: Showdown refused to undo it, or to change it */
        CHOICE_STANDS,
        /** Nothing to do with the choice: a chat message or a command refused */
        UNRELATED,
    }
}

/** What an `|error|` line's text means for the player's choice: only those starting with its kind are about it */
fun parseBattleError(error: String): BattleError {
    val prefix = CHOICE_ERROR_PREFIXES.find { error.startsWith(it) } ?: return BattleError(BattleError.Kind.UNRELATED, error)
    val message = error.removePrefix(prefix).trim()
    val standing = STANDING_CHOICE_ERRORS.entries.find { message.startsWith(it.key) }
    return if (standing != null) BattleError(BattleError.Kind.CHOICE_STANDS, standing.value)
    else BattleError(BattleError.Kind.CHOICE_REFUSED, message)
}

// how Showdown says the choice made before stands (server/room-battle.ts, sim/battle.ts), with what to tell the player
private val STANDING_CHOICE_ERRORS = mapOf(
    // it knows something the player doesn't, e.g. that the Pokémon is trapped
    "Can't undo" to "Your choice stands: undoing it would reveal whether your Pokémon is trapped or its moves disabled",
    // after a refused undo
    "There's nothing to choose" to "Your choice was already made, and can't be changed",
    "Sorry, too late" to "Too late to change your choice: the turn has already started",
)

private val CHOICE_ERROR_PREFIXES = listOf("[Invalid choice]", "[Unavailable choice]")

// the target types Showdown asks a target for(CHOOSABLE_TARGETS of sim/battle-actions.ts)
private val CHOOSABLE_TARGETS = setOf("normal", "any", "adjacentAlly", "adjacentAllyOrSelf", "adjacentFoe")

/** Whether the player picks the target of a move with this target type: only with several active Pokémon */
fun needsTarget(targetType: String?, activeCount: Int): Boolean = activeCount >= 2 && targetType in CHOOSABLE_TARGETS

/**
 * The targets a move of the Pokémon in a slot can be aimed at, as Showdown numbers them: the foes positive, the
 * player's side negative. A port of `Battle.validTargetLoc` of Showdown's sim
 * @param slot the 0-based slot of the Pokémon using the move
 */
fun validTargets(targetType: String?, slot: Int, activeCount: Int): List<Int> {
    if (!needsTarget(targetType, activeCount)) return emptyList()
    val sourceLoc = -(slot + 1)
    val locs = (1..activeCount) + (1..activeCount).map { -it }
    return locs.filter { targetLoc ->
        val isSelf = sourceLoc == targetLoc
        val isFoe = targetLoc > 0
        val acrossFromTargetLoc = -(activeCount + 1 - targetLoc)
        val isAdjacent = if (targetLoc > 0) kotlin.math.abs(acrossFromTargetLoc - sourceLoc) <= 1
        else kotlin.math.abs(targetLoc - sourceLoc) == 1
        when (targetType) {
            "normal" -> isAdjacent
            "adjacentAlly" -> isAdjacent && !isFoe
            "adjacentAllyOrSelf" -> isAdjacent && !isFoe || isSelf
            "adjacentFoe" -> isAdjacent && isFoe
            "any" -> !isSelf
            else -> false
        }
    }
}

/**
 * The targets the player can pick among the [validTargets]: those that haven't fainted, or all of them when there are
 * none, as Helping Hand once the ally fainted. The move then fails, but Showdown takes it, and still asks for a target:
 * it may be the only move left, e.g. under Encore
 */
fun selectableTargets(targets: List<Int>, isFainted: (Int) -> Boolean): List<Int> =
    targets.filterNot(isFainted).ifEmpty { targets }

/**
 * The choices of a move or forced-switch request, made one active slot after the other ("Next (2/2)" in doubles),
 * the slots with nothing to do passing on their own
 * @param choices the choice of each slot so far, null for one to make
 */
data class TurnChoices(val request: BattleRequest, val choices: List<BattleChoice?>) {

    /** The slot whose choice is to make, null once they're all made */
    val currentSlot: Int? get() = choices.indexOfFirst { it == null }.takeIf { it >= 0 }

    val isComplete: Boolean get() = currentSlot == null

    /** The slots the player chooses for, for "2/2" */
    val slotsToChoose: List<Int> get() = (0 until request.activeCount).filter { needsChoice(request, it) }

    fun command(): String = turnChoice(choices.map { it ?: BattleChoice.Pass })

    /** Whether the slot's choice is the fainted Pokémon that Revival Blessing revives, rather than one to send in */
    fun isReviving(slot: Int): Boolean = isReviving(request, slot)

    /**
     * The Pokémon of the team that can be sent in the slot: not active, not fainted, not already chosen for another.
     * Those that can be revived when it's [isReviving]
     */
    fun switchCandidates(slot: Int): List<Int> {
        if (request.kind == BattleRequest.Kind.MOVE && request.active.getOrNull(slot)?.trapped == true) return emptyList()
        return switchInsLeft(request, choices, slot)
    }

    /**
     * Whether the slot can be left empty, for the Pokémon left to go in another one: when more slots must be filled
     * than there are Pokémon to send in, as after a double KO with one left (sim/side.ts, forcedPassesLeft)
     */
    fun canPass(slot: Int): Boolean {
        if (request.kind != BattleRequest.Kind.FORCE_SWITCH || slotsToChoose.any(::isReviving)) return false
        val benched = request.side.pokemon.drop(request.activeCount).count { !it.isFainted }
        val passed = slotsToChoose.count { it != slot && choices[it] == BattleChoice.Pass }
        return slotsToChoose.size - benched - passed > 0
    }

    /** How the Pokémon in the slot can mega evolve, null if it can't: once a battle, so not after another slot chose to */
    fun megaEvolution(slot: Int): MegaEvolution? {
        val mega = request.active.getOrNull(slot)?.megaEvolution ?: return null
        val isTakenByAnother = choices.withIndex().any { (i, choice) -> i != slot && (choice as? BattleChoice.Move)?.megaEvolution != null }
        return mega.takeIf { !isTakenByAnother }
    }

    /** With the choice of the current slot, the next slots that have nothing left to do passing */
    fun choose(choice: BattleChoice): TurnChoices {
        val slot = currentSlot ?: return this
        return copy(choices = choices.toMutableList().also { it[slot] = choice }).passEmptySlots()
    }

    /** Back to the choice of the previous slot the player chose for */
    fun back(): TurnChoices {
        val slot = currentSlot ?: request.activeCount
        val previous = slotsToChoose.lastOrNull { it < slot } ?: return this
        return copy(choices = choices.mapIndexed { i, choice -> if (i >= previous) null else choice }).passEmptySlots()
    }

    private fun passEmptySlots(): TurnChoices {
        var result = this
        while (true) {
            val slot = result.currentSlot ?: return result
            val mustPass = !needsChoice(request, slot) ||
                request.kind == BattleRequest.Kind.FORCE_SWITCH && switchInsLeft(request, result.choices, slot).isEmpty()
            if (!mustPass) return result
            result = result.copy(choices = result.choices.toMutableList().also { it[slot] = BattleChoice.Pass })
        }
    }

    companion object {
        fun of(request: BattleRequest): TurnChoices =
            TurnChoices(request, List(request.activeCount) { null }).passEmptySlots()

        private fun needsChoice(request: BattleRequest, slot: Int): Boolean = when (request.kind) {
            BattleRequest.Kind.FORCE_SWITCH -> request.forceSwitch.getOrNull(slot) == true
            BattleRequest.Kind.MOVE -> {
                val pokemon = request.side.pokemon.getOrNull(slot)
                slot < request.active.size && pokemon != null && !pokemon.isFainted && !pokemon.commanding
            }
            else -> false
        }

        private fun isReviving(request: BattleRequest, slot: Int): Boolean =
            request.kind == BattleRequest.Kind.FORCE_SWITCH && request.side.pokemon.getOrNull(slot)?.reviving == true

        private fun switchInsLeft(request: BattleRequest, choices: List<BattleChoice?>, slot: Int): List<Int> {
            // any fainted Pokémon, the ally on the field too (sim/side.ts, chooseSwitch)
            if (isReviving(request, slot)) {
                return request.side.pokemon.withIndex().filter { (_, pokemon) -> pokemon.isFainted }.map { it.index + 1 }
            }
            val chosen = choices.withIndex()
                .filter { (i, _) -> i != slot }
                .mapNotNull { (it.value as? BattleChoice.Switch)?.pokemonSlot }
                .toSet()
            return request.side.pokemon.withIndex()
                .filter { (i, pokemon) -> i >= request.activeCount && !pokemon.isFainted && (i + 1) !in chosen }
                .map { it.index + 1 }
        }
    }
}
