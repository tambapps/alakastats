package com.tambapps.pokemon.alakastats.infrastructure.showdown

/**
 * All the lines a battle's room received, for the field to be rebuilt from them at any time (the screen opening after
 * the battle started, after a reconnection...)
 * @property generation changes when the log starts over, as when Showdown sends the whole battle again on a rejoin:
 * the lines are then not the continuation of the previous ones
 */
data class ShowdownBattleLog(val generation: Int, val lines: List<String>)

/**
 * A Pokémon on the field, as the battle's lines say it
 * @property species e.g. `Charizard-Mega-Y` once it mega evolved
 * @property boosts its stat stages by Showdown's stat id (atk, def, spa, spd, spe, accuracy, evasion), the ones at 0
 * left out: lost on switching out, as a Pokémon switching in is a new [FieldPokemon], unless Baton Pass passes them on
 * @property volatiles the effects it has until it switches out, by their name without their kind, e.g. `Charge`,
 * `Flash Fire`, `Leech Seed`, `Salt Cure`
 */
data class FieldPokemon(
    val name: String,
    val species: String,
    val isFainted: Boolean = false,
    val boosts: Map<String, Int> = emptyMap(),
    val volatiles: Set<String> = emptySet(),
) {
    fun boost(stat: String): Int = boosts[stat] ?: 0
}

/**
 * The conditions of one side of the field
 * @property conditions what lasts on it by name, e.g. `Reflect`, `Light Screen`, `Aurora Veil`, `Tailwind`,
 * `Stealth Rock`
 * @property spikesLayers the layers of Spikes on it
 */
data class SideState(val conditions: Set<String> = emptySet(), val spikesLayers: Int = 0) {
    fun has(condition: String) = condition in conditions
}

/**
 * The conditions of the whole field
 * @property weather Showdown's id of the weather, e.g. `RainDance`, `SunnyDay`, `Sandstorm`, `Snowscape`, null for none
 * @property fieldConditions what lasts on the whole field by name, e.g. `Electric Terrain`, `Gravity`, `Trick Room`
 * @property sides each side's conditions (p1, p2)
 */
data class FieldState(
    val weather: String? = null,
    val fieldConditions: Set<String> = emptySet(),
    val sides: Map<String, SideState> = emptyMap(),
) {
    fun side(side: String): SideState = sides[side] ?: SideState()

    /** The terrain on the field by name, e.g. `Electric Terrain`, null for none */
    val terrain: String? get() = fieldConditions.firstOrNull { it.endsWith(" Terrain") }
}

/**
 * The state of the battle's timer
 * @property secondsLeft the seconds the player has left for this turn, as Showdown last said it, null if it didn't
 * @property message what Showdown last said about the timer
 * @property secondsLeftIndex the index of the line that said [secondsLeft], to count down from it again each turn
 */
/**
 * A Pokémon of a side's team as the battle showed it: from team preview, then its switches, damage, heals, status
 * @property name its nickname, null until it is sent out
 * @property condition as Showdown gives it, `HP/max status`: exact for the player's Pokémon, out of 100 for the
 * opponent's, e.g. `45/100 brn`, `0 fnt`
 * @property isRevealed whether it was sent out
 * @property isActive whether it is on the field
 * @property moves the moves it used, in the order it first used them
 * @property item the item the battle revealed, null until then
 * @property isItemUsed whether that item is gone: eaten, used up, knocked off
 * @property ability the ability the battle revealed, null until then
 */
data class TeamPokemon(
    val species: String,
    val name: String? = null,
    val condition: String = "100/100",
    val isRevealed: Boolean = false,
    val isActive: Boolean = false,
    val moves: List<String> = emptyList(),
    val item: String? = null,
    val isItemUsed: Boolean = false,
    val ability: String? = null,
    /** Its Speed stat, known for the player's own Pokémon only (from Showdown's request) */
    val speed: Int? = null,
) {
    val isFainted: Boolean get() = isFaintedCondition(condition)
    /** Its HP, from 0 to 1 */
    val hpFraction: Float get() = hpFraction(condition)
    /** e.g. par, empty when healthy */
    val status: String get() = statusOf(condition)
}

data class BattleTimer(
    val isOn: Boolean,
    val secondsLeft: Int?,
    val message: String?,
    val secondsLeftIndex: Int = -1,
    /** The seconds Showdown last told everyone each player has left for this turn, by the player's id */
    val clocks: Map<String, PlayerClock> = emptyMap(),
    /**
     * The players disconnected, by id, with the seconds they had to come back when Showdown last said it, null when it
     * didn't. It only tells them while the timer is on
     */
    val disconnections: Map<String, Int?> = emptyMap(),
    /** The ids of the players who want the timer on, [SHOWDOWN_REQUESTER] for Showdown itself: it's off once none does */
    val requesters: Set<String> = emptySet(),
    /** The index of the last line refusing to turn the timer on, which [message] then is, -1 for none */
    val refusalIndex: Int = -1,
) {
    /**
     * The seconds the player has left for this turn, from the last line that said it: the one Showdown sends them with
     * each request, or one for everyone, the only ones after a reconnection
     */
    fun clockOf(userName: String?): PlayerClock? = listOfNotNull(
        secondsLeft?.let { PlayerClock(it, secondsLeftIndex) },
        userName?.let { clocks[showdownId(it)] },
    ).maxByOrNull { it.index }

    /** Why the timer stays on when the player asks to turn it off, null when it doesn't */
    fun whyStaysOn(userName: String?): String? {
        val others = requesters - userName?.let(::showdownId).orEmpty()
        return when {
            SHOWDOWN_REQUESTER in others -> "The timer can't be turned off: Showdown turned it on for this battle"
            others.isNotEmpty() -> "The timer stays on until your opponent turns it off too"
            else -> null
        }
    }

    companion object {
        /** No player's id: the timer Showdown turns on by itself, as in some best-of sets */
        const val SHOWDOWN_REQUESTER = "~"
    }
}

/** The seconds a player has, with the index of the line that said it */
data class PlayerClock(val seconds: Int, val index: Int)

/**
 * The next game of a best-of set, once a game ended
 * @property command what to send to the game's room to say the player is ready, null once they said it and wait
 * for the opponent
 */
data class NextGamePrompt(val command: String?)

/**
 * What the app needs from the lines of a battle's room
 * @property request the last request, with [requestIndex] the index of its line
 * @property players the players' names by side, `p1` and `p2`
 * @property field the Pokémon on the field by position, e.g. `p2a`
 * @property lastError the last `|error|` line (an invalid choice), with [lastErrorIndex] its index, -1 for none
 * @property winner the winner's name once the game is won, [isTie] once it's tied
 */
data class ShowdownBattleState(
    val request: BattleRequest? = null,
    val requestIndex: Int = -1,
    /** Whether the player already answered the request, which Showdown only says when they join the battle again */
    val isChoiceSent: Boolean = false,
    val players: Map<String, String> = emptyMap(),
    val field: Map<String, FieldPokemon> = emptyMap(),
    /** Each side's team (p1, p2), in team preview's order, then the Pokémon sent out it didn't show */
    val teams: Map<String, List<TeamPokemon>> = emptyMap(),
    /** Each side's open team sheet (p1, p2), once both players accepted to show them */
    val sheets: Map<String, List<TeamSheetPokemon>> = emptyMap(),
    val turn: Int = 0,
    val timer: BattleTimer = BattleTimer(false, null, null),
    val lastError: String? = null,
    val lastErrorIndex: Int = -1,
    val winner: String? = null,
    val isTie: Boolean = false,
    val nextGame: NextGamePrompt? = null,
    /** The seconds before the next game of a best-of set starts, ready or not, when Showdown last said it */
    val nextGameClock: PlayerClock? = null,
    val title: String? = null,
    /** The weather, terrains and other conditions of the field and of each side */
    val conditions: FieldState = FieldState(),
) {
    val isEnded: Boolean get() = winner != null || isTie

    /**
     * The side of the player: the request's, else the one with their name
     * @param userName the name the player is logged in with
     */
    fun mySide(userName: String?): String? = request?.side?.id?.ifEmpty { null }
        ?: players.entries.find { userName != null && showdownId(it.value) == showdownId(userName) }?.key

    /** The Pokémon at a target of a move, numbered as Showdown does: the foes positive, the player's side negative */
    fun targetAt(target: Int, mySide: String): FieldPokemon? {
        val side = if (target > 0) (if (mySide == "p1") "p2" else "p1") else mySide
        return field[side + ('a' + (kotlin.math.abs(target) - 1))]
    }
}

/** Reads the lines of a battle's room */
fun readBattleLog(lines: List<String>): ShowdownBattleState {
    var state = ShowdownBattleState()
    val field = mutableMapOf<String, FieldPokemon>()
    val players = mutableMapOf<String, String>()
    val teams = mutableMapOf<String, MutableList<TeamPokemon>>()
    val stays = mutableMapOf<String, FieldStay>()
    // updates the team member of a Pokémon's ident (p1a: Name, or p1: Name off the field)
    fun updateMember(ident: String?, update: (TeamPokemon) -> TeamPokemon) {
        if (ident == null || !ident.contains(": ")) return
        val team = teams[ident.take(2)] ?: return
        val index = team.indexOfFirst { it.name == name(ident) }
        if (index >= 0) team[index] = update(team[index])
    }
    val sheets = mutableMapOf<String, List<TeamSheetPokemon>>()
    var conditions = FieldState()
    for ((index, line) in lines.withIndex()) {
        if (!line.startsWith('|')) continue
        val parts = line.split('|')
        // an item or an ability revealed by its effect: see effectOwner (not for |-ability|, whose [of] is the Pokémon
        // Trace copied, nor |-enditem|, which Pickpocket's victim says)
        val of = parts.firstOrNull { it.startsWith("[of] ") }?.removePrefix("[of] ")
        val from = parts.firstOrNull { it.startsWith("[from]") }?.removePrefix("[from]")?.trim()
        if (from != null && parts.getOrNull(1) !in setOf("-ability", "-enditem")) {
            val owner = effectOwner(parts[1], from, subject = parts.getOrNull(2), of = of)
            if (from.startsWith("item: ")) {
                val item = from.removePrefix("item: ")
                // a berry heals once eaten: its effect doesn't give it back
                updateMember(owner) { it.copy(item = item, isItemUsed = it.isItemUsed && it.item == item) }
            }
            if (from.startsWith("ability: ")) updateMember(owner) { it.copy(ability = from.removePrefix("ability: ")) }
        }
        when (parts.getOrNull(1)) {
            "showteam" -> {
                val side = parts.getOrNull(2) ?: continue
                sheets[side] = parsePackedTeam(parts.drop(3).joinToString("|"))
            }
            // a move called by another (Metronome, Copycat) says where it's from: it isn't one of the Pokémon's
            "move" -> if (parts.none { it.startsWith("[from]") }) {
                val move = parts.getOrNull(3)?.trim()?.ifEmpty { null } ?: continue
                updateMember(parts[2]) { if (move in it.moves) it else it.copy(moves = it.moves + move) }
                stays[position(parts[2])]?.moves?.add(move)
            }
            "-item" -> {
                val item = parts.getOrNull(3)?.trim()?.ifEmpty { null } ?: continue
                updateMember(parts[2]) { it.copy(item = item, isItemUsed = false) }
                // Magician says nothing of its victim, which no longer has it
                if (from in STEALING_ABILITIES) updateMember(of) { it.copy(item = item, isItemUsed = true) }
            }
            "-enditem" -> {
                val item = parts.getOrNull(3)?.trim()?.ifEmpty { null } ?: continue
                updateMember(parts[2]) { it.copy(item = item, isItemUsed = true) }
            }
            "-ability" -> {
                val ability = parts.getOrNull(3)?.trim()?.ifEmpty { null } ?: continue
                updateMember(parts[2]) { it.copy(ability = ability) }
            }
            "clearpoke" -> teams.clear()
            "poke" -> {
                val side = parts.getOrNull(2) ?: continue
                val species = parts.getOrNull(3)?.substringBefore(',')?.trim()?.ifEmpty { null } ?: continue
                teams.getOrPut(side) { mutableListOf() }.add(TeamPokemon(species))
            }
            "-damage", "-heal", "-sethp" -> {
                val condition = parts.getOrNull(3)?.trim()?.ifEmpty { null } ?: continue
                updateMember(parts.getOrNull(2)) { it.copy(condition = condition) }
            }
            "-status" -> {
                val status = parts.getOrNull(3)?.trim().orEmpty()
                updateMember(parts.getOrNull(2)) { it.copy(condition = withStatus(it.condition, status)) }
            }
            "-curestatus" -> updateMember(parts.getOrNull(2)) { it.copy(condition = withStatus(it.condition, "")) }
            "-cureteam" -> {
                val team = teams[parts.getOrNull(2)?.take(2)] ?: continue
                for (i in team.indices) team[i] = team[i].copy(condition = withStatus(team[i].condition, ""))
            }
            "request" -> parseBattleRequest(line)?.let {
                state = state.copy(request = it, requestIndex = index, isChoiceSent = false)
            }
            "sentchoice" -> state = state.copy(isChoiceSent = true)
            "player" -> {
                val side = parts.getOrNull(2)
                val name = parts.getOrNull(3)
                if (side != null && !name.isNullOrEmpty()) players[side] = name
            }
            "title" -> state = state.copy(title = line.removePrefix("|title|"))
            "switch", "drag" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                val species = parts.getOrNull(3).orEmpty().substringBefore(',').trim()
                val name = name(parts[2])
                val condition = parts.getOrNull(4)?.trim()?.ifEmpty { null }
                val previous = field[position]
                field[position] = FieldPokemon(
                    name = name,
                    species = species,
                    isFainted = condition?.endsWith("fnt") == true,
                    boosts = previous?.boosts?.takeIf { from == BATON_PASS }.orEmpty(),
                    volatiles = when (from) {
                        BATON_PASS -> previous?.volatiles.orEmpty() - NOT_PASSED_EFFECTS
                        SHED_TAIL -> previous?.volatiles.orEmpty().filterTo(mutableSetOf()) { it == SUBSTITUTE }
                        else -> emptySet()
                    },
                )
                val team = teams.getOrPut(position.take(2)) { mutableListOf() }
                val memberIndex = team.memberIndexOf(name, species)
                stays[position] = FieldStay(before = team.getOrNull(memberIndex))
                val member = (team.getOrNull(memberIndex) ?: TeamPokemon(species))
                    .copy(name = name, species = species, isRevealed = true)
                    .let { if (condition != null) it.copy(condition = condition) else it }
                if (memberIndex >= 0) team[memberIndex] = member else team.add(member)
            }
            // the end of an Illusion: what happened to the imitated Pokémon since it came in happened to this one, which
            // was on the field all along
            "replace" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                val species = parts.getOrNull(3).orEmpty().substringBefore(',').trim()
                val name = name(parts[2])
                val side = position.take(2)
                val disguise = field[position]
                field[position] = disguise?.copy(name = name, species = species) ?: FieldPokemon(name, species)
                val team = teams.getOrPut(side) { mutableListOf() }
                val stay = stays[position]
                val disguisedIndex = team.indexOfFirst { disguise != null && it.name == disguise.name }
                val seen = team.getOrNull(disguisedIndex)
                // the imitated Pokémon as it was, unless it is really on the field too: the battle's lines name both the same
                val isReallyOnField = field.any { (other, pokemon) ->
                    other != position && other.startsWith(side) && pokemon.name == disguise?.name
                }
                if (stay != null && seen != null && !isReallyOnField) {
                    if (stay.before != null) team[disguisedIndex] = stay.before else team.removeAt(disguisedIndex)
                }
                val memberIndex = team.memberIndexOf(name, species)
                val member = (team.getOrNull(memberIndex) ?: TeamPokemon(species)).let {
                    val revealedItem = seen != null && (seen.item != stay?.before?.item || seen.isItemUsed != stay?.before?.isItemUsed)
                    it.copy(
                        name = name,
                        species = species,
                        isRevealed = true,
                        condition = seen?.condition ?: it.condition,
                        moves = (it.moves + stay?.moves.orEmpty()).distinct(),
                        item = if (revealedItem) seen.item else it.item,
                        isItemUsed = if (revealedItem) seen.isItemUsed else it.isItemUsed,
                        ability = "Illusion",
                    )
                }
                if (memberIndex >= 0) team[memberIndex] = member else team.add(member)
            }
            "detailschange", "-formechange" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                val species = parts.getOrNull(3).orEmpty().substringBefore(',').trim()
                field[position]?.let { field[position] = it.copy(species = species) }
                // a mega evolution is for the rest of the battle, a forme change only while on the field
                if (parts[1] == "detailschange") updateMember(parts[2]) { it.copy(species = species) }
            }
            "faint" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                field[position]?.let { field[position] = it.copy(isFainted = true) }
                updateMember(parts[2]) { it.copy(condition = "0 fnt") }
            }
            "swap" -> {
                // Ally Switch: the Pokémon goes to the given position, the one there to its own
                val position = position(parts.getOrNull(2)) ?: continue
                val to = parts.getOrNull(3)?.toIntOrNull() ?: continue
                val other = position.dropLast(1) + ('a' + to)
                if (other != position) {
                    val moved = field[position]
                    val replaced = field[other]
                    if (moved != null) field[other] = moved else field.remove(other)
                    if (replaced != null) field[position] = replaced else field.remove(position)
                    val movedStay = stays[position]
                    val replacedStay = stays[other]
                    if (movedStay != null) stays[other] = movedStay else stays.remove(other)
                    if (replacedStay != null) stays[position] = replacedStay else stays.remove(position)
                }
            }
            "-boost", "-unboost" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                val stat = parts.getOrNull(3)?.trim()?.ifEmpty { null } ?: continue
                val amount = parts.getOrNull(4)?.trim()?.toIntOrNull() ?: continue
                val sign = if (parts[1] == "-boost") 1 else -1
                field[position]?.let { field[position] = it.withBoost(stat, it.boost(stat) + sign * amount) }
            }
            // Belly Drum, Anger Point
            "-setboost" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                val stat = parts.getOrNull(3)?.trim()?.ifEmpty { null } ?: continue
                val amount = parts.getOrNull(4)?.trim()?.toIntOrNull() ?: continue
                field[position]?.let { field[position] = it.withBoost(stat, amount) }
            }
            // Clear Smog, Haze (all of them), White Herb (the negative ones), Spectral Thief (the target's positive ones)
            "-clearboost", "-clearnegativeboost", "-clearpositiveboost" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                val keep: (Int) -> Boolean = when (parts[1]) {
                    "-clearnegativeboost" -> { stage -> stage > 0 }
                    "-clearpositiveboost" -> { stage -> stage < 0 }
                    else -> { _ -> false }
                }
                field[position]?.let { pokemon -> field[position] = pokemon.copy(boosts = pokemon.boosts.filterValues(keep)) }
            }
            "-clearallboost" -> for ((position, pokemon) in field.toMap()) field[position] = pokemon.copy(boosts = emptyMap())
            // Psych Up: the second Pokémon's boosts copied to the first
            "-copyboost" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                val source = field[position(parts.getOrNull(3)) ?: continue] ?: continue
                field[position]?.let { field[position] = it.copy(boosts = source.boosts) }
            }
            // Guard Swap, Power Swap (the stats it says), Heart Swap (all of them)
            "-swapboost" -> {
                val first = position(parts.getOrNull(2)) ?: continue
                val second = position(parts.getOrNull(3)) ?: continue
                val stats = parts.getOrNull(4)?.takeUnless { it.startsWith("[") }?.split(',')
                    ?.mapNotNull { it.trim().ifEmpty { null } }?.toSet()?.ifEmpty { null }
                val firstPokemon = field[first] ?: continue
                val secondPokemon = field[second] ?: continue
                fun FieldPokemon.withBoostsOf(other: FieldPokemon) = copy(
                    boosts = if (stats == null) other.boosts else boosts - stats + other.boosts.filterKeys { it in stats }
                )
                field[first] = firstPokemon.withBoostsOf(secondPokemon)
                field[second] = secondPokemon.withBoostsOf(firstPokemon)
            }
            // Topsy-Turvy
            "-invertboost" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                field[position]?.let { pokemon -> field[position] = pokemon.copy(boosts = pokemon.boosts.mapValues { -it.value }) }
            }
            "-start", "-end" -> {
                val position = position(parts.getOrNull(2)) ?: continue
                val effect = effectName(parts.getOrNull(3)) ?: continue
                field[position]?.let { pokemon ->
                    field[position] = pokemon.copy(
                        volatiles = if (parts[1] == "-start") pokemon.volatiles + effect else pokemon.volatiles - effect
                    )
                }
            }
            "-weather" -> {
                val weather = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() && it != "none" }
                conditions = conditions.copy(weather = weather)
            }
            "-fieldstart" -> {
                val effect = effectName(parts.getOrNull(2)) ?: continue
                // a new terrain replaces the previous one
                val kept = if (effect.endsWith(" Terrain")) conditions.fieldConditions.filterNot { it.endsWith(" Terrain") }
                else conditions.fieldConditions
                conditions = conditions.copy(fieldConditions = kept.toSet() + effect)
            }
            "-fieldend" -> {
                val effect = effectName(parts.getOrNull(2)) ?: continue
                conditions = conditions.copy(fieldConditions = conditions.fieldConditions - effect)
            }
            "-sidestart", "-sideend" -> {
                val side = parts.getOrNull(2)?.take(2)?.takeIf { it.length == 2 && it[0] == 'p' } ?: continue
                val effect = effectName(parts.getOrNull(3)) ?: continue
                val sideState = conditions.side(side)
                val updated = when {
                    parts[1] == "-sideend" -> sideState.copy(
                        conditions = sideState.conditions - effect,
                        spikesLayers = if (effect == SPIKES) 0 else sideState.spikesLayers,
                    )
                    effect == SPIKES -> sideState.copy(spikesLayers = minOf(sideState.spikesLayers + 1, MAX_SPIKES_LAYERS))
                    else -> sideState.copy(conditions = sideState.conditions + effect)
                }
                conditions = conditions.copy(sides = conditions.sides + (side to updated))
            }
            // Court Change
            "-swapsideconditions" -> conditions = conditions.copy(
                sides = mapOf("p1" to conditions.side("p2"), "p2" to conditions.side("p1"))
            )
            "turn" -> state = state.copy(
                turn = parts.getOrNull(2)?.toIntOrNull() ?: state.turn,
                // what was said of the previous turn. The player's own seconds come with their request, before this line
                timer = state.timer.copy(clocks = emptyMap()),
            )
            "inactive" -> {
                val message = line.removePrefix("|inactive|")
                val seconds = SECONDS_LEFT.find(message)?.groupValues?.get(1)?.toIntOrNull()
                var timer = state.timer.copy(isOn = true, message = message)
                if (seconds != null) timer = timer.copy(secondsLeft = seconds, secondsLeftIndex = index)
                PLAYER_SECONDS_LEFT.find(message)?.destructured?.let { (player, left) ->
                    timer = timer.copy(clocks = timer.clocks + (showdownId(player) to PlayerClock(left.toInt(), index)))
                }
                DISCONNECTED.find(message)?.destructured?.let { (player, left) ->
                    val secondsToReconnect = if (left == "a minute") 60 else left.substringBefore(' ').toIntOrNull()
                    timer = timer.copy(disconnections = timer.disconnections + (showdownId(player) to secondsToReconnect))
                }
                SECONDS_TO_RECONNECT.find(message)?.destructured?.let { (player, left) ->
                    timer = timer.copy(disconnections = timer.disconnections + (showdownId(player) to left.toInt()))
                }
                RECONNECTED.find(message)?.destructured?.let { (player) ->
                    timer = timer.copy(disconnections = timer.disconnections - showdownId(player))
                }
                if (message.startsWith("Battle timer is ON")) {
                    val requester = REQUESTED_BY.find(message)?.groupValues?.get(1)?.let(::showdownId)
                    timer = timer.copy(requesters = setOf(requester ?: BattleTimer.SHOWDOWN_REQUESTER))
                }
                ALSO_WANTS_TIMER.find(message)?.destructured?.let { (player) ->
                    timer = timer.copy(requesters = timer.requesters + showdownId(player))
                }
                NO_LONGER_WANTS_TIMER.find(message)?.destructured?.let { (player) ->
                    timer = timer.copy(requesters = timer.requesters - showdownId(player))
                }
                // between two games, only said of those who aren't ready, the time being the same for both
                SECONDS_TO_CONFIRM.find(message)?.destructured?.let { (player, left) ->
                    state = state.copy(nextGameClock = PlayerClock(left.toInt(), index))
                    // back, which Showdown doesn't say once the game ended: they'd have the time to reconnect instead
                    timer = timer.copy(disconnections = timer.disconnections - showdownId(player))
                }
                state = state.copy(timer = timer)
            }
            "inactiveoff" -> {
                val message = line.removePrefix("|inactiveoff|")
                // also how Showdown refuses to turn it on, which leaves it as it is
                val isOff = message.startsWith("Battle timer is now OFF")
                val isRefusal = message.startsWith("The timer can't be")
                state = state.copy(
                    timer = if (isOff) BattleTimer(false, null, message)
                    else state.timer.copy(message = message, refusalIndex = if (isRefusal) index else state.timer.refusalIndex)
                )
            }
            "error" -> state = state.copy(lastError = line.removePrefix("|error|"), lastErrorIndex = index)
            "win" -> state = state.copy(winner = line.removePrefix("|win|"))
            "tie" -> state = state.copy(isTie = true)
            "c" -> {
                // a best-of set asks the players whether they're ready for the next game with a button, as an html
                // message in the battle's room, which it empties once the game starts
                val message = parts.drop(3).joinToString("|")
                if (message.startsWith("/uhtml controls,")) {
                    val html = message.removePrefix("/uhtml controls,")
                    val command = READY_COMMAND.find(html)?.groupValues?.get(1)?.replace("&#x2f;", "/")
                    state = state.copy(
                        nextGame = when {
                            command != null -> NextGamePrompt(command)
                            html.contains("waiting for opponent") -> NextGamePrompt(null)
                            else -> null
                        }
                    )
                }
            }
        }
    }
    val activeNames = field.filterValues { !it.isFainted }.map { (position, pokemon) -> position.take(2) to pokemon.name }.toSet()
    val teamsWithActive = teams.mapValues { (side, team) ->
        team.map { it.copy(isActive = it.name != null && (side to it.name) in activeNames) }
    }
    return state.copy(field = field, players = players, teams = teamsWithActive, sheets = sheets, conditions = conditions)
}

/**
 * A Pokémon's stay on the field since it came in, for an Illusion to give it back to the Pokémon it really was
 * @property before the team member as it was before it, null for one team preview didn't show
 * @property moves the moves used during it
 */
private class FieldStay(val before: TeamPokemon?, val moves: MutableSet<String> = mutableSetOf())

// a Pokémon's team member: by its name once sent out, by its species from team preview the first time, -1 for none
private fun List<TeamPokemon>.memberIndexOf(name: String, species: String): Int =
    indexOfFirst { it.name == name }.takeIf { it >= 0 }
        ?: indexOfFirst { it.name == null && isSameSpecies(it.species, species) }

private const val SPIKES = "Spikes"
private const val MAX_SPIKES_LAYERS = 3
private const val MAX_BOOST_STAGE = 6
private const val BATON_PASS = "Baton Pass"
private const val SHED_TAIL = "Shed Tail"
private const val SUBSTITUTE = "Substitute"
// the effects Baton Pass doesn't pass on (Showdown's noCopy)
private val NOT_PASSED_EFFECTS = setOf(
    "Attract", "Defense Curl", "Destiny Bond", "Disable", "Encore", "Flash Fire", "Foresight", "Glaive Rush", "Imprison",
    "Lock-On", "Minimize", "Miracle Eye", "Nightmare", "Protosynthesis", "Quark Drive", "Salt Cure", "Smack Down",
    "Stockpile", "Syrup Bomb", "Torment", "Yawn",
)

private fun FieldPokemon.withBoost(stat: String, stage: Int): FieldPokemon {
    val clamped = stage.coerceIn(-MAX_BOOST_STAGE, MAX_BOOST_STAGE)
    return copy(boosts = if (clamped == 0) boosts - stat else boosts + (stat to clamped))
}

private val STEALING_ABILITIES = setOf("ability: Magician", "ability: Pickpocket")

/**
 * The Pokémon whose item or ability [from] is, in a line about [subject]: [of] in general (Rocky Helmet's damage,
 * Drought's sun), but the subject itself when it heals (Water Absorb, Shell Bell, whose [of] is the other Pokémon of
 * the attack) or gets an item (Magician, Pickpocket, whose [of] is the victim)
 */
private fun effectOwner(line: String, from: String, subject: String?, of: String?): String? = when (line) {
    // healed by its ally's
    "-heal" -> if (from == "ability: Hospitality") of ?: subject else subject
    // the item Frisk shows is the subject's, Frisk isn't
    "-item" -> if (from == "ability: Frisk") of ?: subject else subject
    else -> of ?: subject
}

// an effect's name without its kind:`move: Light Screen` -> Light Screen, `ability: Flash Fire` -> Flash Fire
private fun effectName(effect: String?): String? =
    effect?.trim()?.substringAfter(": ")?.trim()?.ifEmpty { null }

// whether a species seen on the field is the one team preview showed: Showdown hides some formes there (Urshifu-*)
// and a Mega Evolution keeps the Pokémon's name
internal fun isSameSpecies(previewSpecies: String, species: String): Boolean = when {
    previewSpecies == species -> true
    previewSpecies.endsWith("-*") -> previewSpecies.dropLast(2).let { species == it || species.startsWith("$it-") }
    else -> species.startsWith("$previewSpecies-Mega")
}

internal fun isFaintedCondition(condition: String): Boolean =
    condition.endsWith("fnt") || condition.substringBefore(' ').substringBefore('/') == "0"

internal fun hpFraction(condition: String): Float {
    if (isFaintedCondition(condition)) return 0f
    val hp = condition.substringBefore(' ')
    val current = hp.substringBefore('/').toFloatOrNull() ?: return 1f
    val max = hp.substringAfter('/', "").toFloatOrNull()?.takeIf { it > 0f } ?: 100f
    return (current / max).coerceIn(0f, 1f)
}

internal fun statusOf(condition: String): String = condition.substringAfter(' ', "").takeIf { it != "fnt" }.orEmpty()

private fun withStatus(condition: String, status: String): String =
    if (isFaintedCondition(condition)) condition
    else condition.substringBefore(' ') + if (status.isEmpty()) "" else " $status"

/** Whether a line of a battle's room is for the app rather than for the field, which would show it as is */
fun isAppOnlyBattleLine(line: String): Boolean =
    APP_ONLY_PREFIXES.any { line.startsWith(it) } || line.startsWith("|c|") && line.contains("|/uhtml controls,")

/**
 * The id of the user who wrote a chat message line (`|c|name|message`, `|c:|timestamp|name|message`, `|chat|name|message`),
 * null for another line. The name may start with the user's rank (`+name`, ` name`), which the id leaves out. Showdown's
 * own messages are written by `~`, whose id is empty
 */
fun chatSenderId(line: String): String? {
    val parts = line.split('|', limit = 5)
    val name = when (parts.getOrNull(1)) {
        "c", "chat" -> parts.getOrNull(2)
        "c:" -> parts.getOrNull(3)
        else -> null
    } ?: return null
    return showdownId(name)
}

private val APP_ONLY_PREFIXES = listOf(
    "|request|", "|sentchoice|", "|init|", "|title|", "|noinit|", "|deinit|", "|error|", "|tempnotify", "|controlshtml|",
    "|fieldhtml|", "|selectorhtml|", "|bigerror|", "|popup|", "|updatesearch|", "|cantleave|", "|allowleave|",
)

// what Showdown sends the player only at each request, e.g. "Time left: 45 sec this turn | 280 sec total"
private val SECONDS_LEFT = Regex("^Time left: (\\d+) sec this turn")
// what it tells everyone, e.g. "Alice has 30 seconds left.", "Alice reconnected and has 45 seconds left."
private val PLAYER_SECONDS_LEFT = Regex("^(.+?)(?: reconnected and)? has (\\d+) seconds left(?: this turn)?\\.$")
// "Alice disconnected and has a minute to reconnect!", "… and has 45 seconds to reconnect!", "… and has no disconnection
// time left!", "Alice disconnected!"
private val DISCONNECTED = Regex("^(.+?) disconnected(?: and has (.+?)(?: to reconnect)?)?!$")
private val SECONDS_TO_RECONNECT = Regex("^(.+?)(?: disconnected and)? has (\\d+) seconds to reconnect!$")
private val RECONNECTED = Regex("^(.+?) reconnected(?: and has .+)?\\.$")
// who wants the timer: "Battle timer is ON: … (requested by Alice)", "Bob also wants the timer to be on.", "Alice no
// longer wants the timer on, but the timer is staying on because bob still does."
private val REQUESTED_BY = Regex("\\(requested by (.+)\\)$")
private val ALSO_WANTS_TIMER = Regex("^(.+) also wants the timer to be on\\.$")
private val NO_LONGER_WANTS_TIMER = Regex("^(.+?) no longer wants the timer on")
private val SECONDS_TO_CONFIRM = Regex("^(.+?) has (\\d+) seconds? to confirm battle start!$")
private val READY_COMMAND = Regex("value=\"([^\"]*/confirmready)\"")

// `p2a: Nickname` -> p2a
private fun position(ident: String?): String? =
    ident?.substringBefore(':')?.trim()?.takeIf { it.length == 3 && it[0] == 'p' && it[2] in 'a'..'c' }

private fun name(ident: String) = ident.substringAfter(": ").trim()
