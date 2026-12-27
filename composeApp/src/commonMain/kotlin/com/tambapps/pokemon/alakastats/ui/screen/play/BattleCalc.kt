package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.Stat
import com.tambapps.pokemon.alakastats.domain.model.PresetSet
import com.tambapps.pokemon.alakastats.domain.model.PresetSets
import com.tambapps.pokemon.alakastats.infrastructure.showdown.FieldPokemon
import com.tambapps.pokemon.alakastats.infrastructure.showdown.FieldState
import com.tambapps.pokemon.alakastats.infrastructure.showdown.RequestPokemon
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownBattleState
import com.tambapps.pokemon.alakastats.infrastructure.showdown.TeamPokemon
import com.tambapps.pokemon.alakastats.infrastructure.showdown.TeamSheetPokemon
import com.tambapps.pokemon.alakastats.infrastructure.showdown.sheetOf
import com.tambapps.pokemon.alakastats.infrastructure.showdown.showdownId
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.DamageCalcPokemonState
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.DamageCalcResult
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.MAX_MOVES
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.MAX_STAT_POINTS_PER_STAT
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.MAX_TOTAL_STAT_POINTS
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.STATS
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.calcMoveResult
import com.tambapps.pokemon.champions.data.Ability
import com.tambapps.pokemon.champions.data.ChampionsDex
import com.tambapps.pokemon.champions.data.Item
import com.tambapps.pokemon.champions.data.Move
import com.tambapps.pokemon.champions.engine.BattleFormat
import com.tambapps.pokemon.champions.engine.Battlefield
import com.tambapps.pokemon.champions.engine.SideConditions
import com.tambapps.pokemon.champions.engine.Status
import com.tambapps.pokemon.champions.engine.Terrain
import com.tambapps.pokemon.champions.engine.Weather
import com.tambapps.pokemon.champions.engine.terrainSetOnField
import com.tambapps.pokemon.champions.engine.weatherSetOnField
import kotlin.math.roundToInt

/** Where the nature and stat points of a Pokémon of the battle calc come from */
enum class SpreadSource(val label: String) {
    TEAM("Your team's set"),
    DEDUCED("Deduced from its stats"),
    PRESET("Preset set"),
    CUSTOM("Custom"),
    UNKNOWN("No set known: 0 SP"),
}

/**
 * The nature and stat points assumed for an opponent's Pokémon, kept for the next games against the same opponent (a
 * best-of-3)
 */
data class AssumedSpread(
    val nature: Nature,
    val statPoints: Map<Stat, Int>,
    val presetName: String?,
    val source: SpreadSource,
    /** The item assumed for it, when the battle didn't reveal it */
    val item: String? = null,
)

/** The spreads assumed for the opponents' Pokémon, for the app's session */
class BattleCalcMemory {
    private val spreads = mutableMapOf<String, AssumedSpread>()

    fun spreadOf(opponent: String?, species: PokemonName): AssumedSpread? = spreads[key(opponent, species)]

    fun remember(opponent: String?, species: PokemonName, spread: AssumedSpread) {
        spreads[key(opponent, species)] = spread
    }

    private fun key(opponent: String?, species: PokemonName) = "${opponent?.let(::showdownId).orEmpty()}:${species.normalized.value}"
}

/**
 * A Pokémon of the battle in the calc: its calc state, filled from what the battle knows of it
 * @property key its nickname for the player's Pokémon, its index in the team for the opponent's
 * @property baseSpecies its species out of a Mega Evolution, the one its sets are found by
 */
class BattleCalcPokemon internal constructor(
    val isMine: Boolean,
    val key: String,
    val baseSpecies: PokemonName,
    presetSetsOf: (PokemonName) -> List<PresetSet> = { emptyList() },
) {
    val state = DamageCalcPokemonState(baseSpecies, "", "", List(MAX_MOVES) { "" }).apply { this.presetSetsOf = presetSetsOf }

    /** Its nickname, null until it is sent out */
    var name by mutableStateOf<String?>(null)
        internal set
    /** Its species in the battle, e.g. `Charizard-Mega-Y` */
    var species by mutableStateOf(baseSpecies.value)
        internal set
    var isActive by mutableStateOf(false)
        internal set
    var isFainted by mutableStateOf(false)
        internal set
    /** Whether it was sent out */
    var isRevealed by mutableStateOf(false)
        internal set
    /** Its HP, from 0 to 1, as the battle shows it */
    var hpFraction by mutableStateOf(1f)
        internal set
    var spreadSource by mutableStateOf(SpreadSource.UNKNOWN)
        internal set
    /** The preset set its nature and stat points are, null for another one */
    var presetName by mutableStateOf<String?>(null)
        internal set
    /** What the battle or the open team sheet tells for sure of it (the item, the ability, the moves), for the UI */
    var knownFacts by mutableStateOf<List<String>>(emptyList())
        internal set

    /** Its nature when the open team sheet shows it, which an assumed spread doesn't change */
    var knownNature by mutableStateOf<Nature?>(null)
        internal set

    val displayName: String get() = name ?: species.removeSuffix("-*")

    /** Whether the calc shows it mega evolved before it does, with its Mega's ability (Drought's sun included) */
    var previewsMega by mutableStateOf(false)
        internal set

    // whether a Pokémon of its team already mega evolved, which no other one can then
    internal var isMegaUsedBySide by mutableStateOf(false)

    /** Whether it can still mega evolve: its item is its Mega Stone and its team didn't mega evolve yet */
    val canMegaEvolve: Boolean
        get() = !isMegaUsedBySide && !isMegaForm(PokemonName(species)) && state.megaFormOfItem != null

    // the moves of its preset, to complete the moves the battle revealed
    internal var presetMoves: List<String> = emptyList()
    internal var applied: BattleFacts? = null
    internal var isFilled = false
}

/** What the battle says of one Pokémon, applied to its calc state when it changes */
internal data class BattleFacts(
    val form: PokemonName,
    val item: String?,
    val ability: String?,
    val moves: List<String>?,
    val hpPercent: Int,
    val exactHp: Int?,
    val maxHp: Int?,
    val status: Status,
    val boosts: Map<Stat, Int>,
)

/**
 * The conditions of the field the battle calc uses: the battle's, which the player can change until the battle
 * changes them
 */
data class CalcConditions(
    val weather: Weather = Weather.NONE,
    val terrain: Terrain = Terrain.NONE,
    val isGravity: Boolean = false,
    val mySide: CalcSideConditions = CalcSideConditions(),
    val foeSide: CalcSideConditions = CalcSideConditions(),
)

/** The weather or terrain a Mega's ability sets when it evolves, e.g. Mega Charizard Y's Drought's sun */
data class MegaFieldEffect(val megaName: String, val ability: Ability, val weather: Weather?, val terrain: Terrain?)

/** The conditions of one side that change the damage */
data class CalcSideConditions(
    val hasReflect: Boolean = false,
    val hasLightScreen: Boolean = false,
    val hasAuroraVeil: Boolean = false,
    val hasHelpingHand: Boolean = false,
    val spikesLayers: Int = 0,
    val hasStealthRock: Boolean = false,
)

/**
 * The damage calc of a battle of the Play section: each Pokémon of both teams as a calc state filled from the battle
 * (the player's exact sets, the opponent's open team sheet, what was revealed, the preset sets for the rest), the field's
 * conditions, and the results of the moves of one against another, the damage calc's exactly
 */
class BattleCalc(private val memory: BattleCalcMemory) {

    /** The player's Pokémon, in the request's order: the active ones first */
    val mine = mutableStateListOf<BattleCalcPokemon>()
    /** The opponent's Pokémon, in team preview's order */
    val foes = mutableStateListOf<BattleCalcPokemon>()

    /**
     * The opponent's Pokémon that can still battle: all those of team preview until as many were sent out as the player
     * brought, then only those, the others having stayed behind
     */
    val remainingFoes: List<BattleCalcPokemon>
        get() {
            val revealed = foes.filter { it.isRevealed }
            val brought = if (mine.isNotEmpty() && revealed.size >= mine.size) revealed else foes
            return brought.filterNot { it.isFainted }
        }

    var conditions by mutableStateOf(CalcConditions())
        private set
    private var battleConditions: CalcConditions? = null

    /**
     * The full calc of the player's Pokémon or the opponent's at [index] of its team: against a Pokémon of the other side
     * on the field (else the first not fainted), null until the battle shows both
     */
    fun calcOf(isMine: Boolean, index: Int, name: String?): FullCalcRequest? {
        val attacker = (if (isMine) mine.find { it.key == name } else foes.getOrNull(index)) ?: return null
        val others = (if (isMine) foes else mine).filterNot { it.isFainted }
        val defender = others.firstOrNull { it.isActive } ?: others.firstOrNull() ?: return null
        return FullCalcRequest(attacker, defender)
    }

    var presetSets: PresetSets = PresetSets.EMPTY
        private set
    private var teamSets: List<Pokemon> = emptyList()
    private var lastUpdate: Update? = null
    private var foeVolatiles: Map<String, FieldPokemon> = emptyMap()
    private var myVolatiles: Map<String, FieldPokemon> = emptyMap()

    /**
     * Shows [pokemon] mega evolved, or not, before it does: its Mega's stats, type and ability, and the weather or
     * terrain that ability sets. A team mega evolving once, the other Pokémon of its team no longer are
     */
    fun setMegaPreview(pokemon: BattleCalcPokemon, previewsMega: Boolean) {
        val team = if (pokemon.isMine) mine else foes
        if (team.all { it.previewsMega == (previewsMega && it === pokemon) }) return
        team.forEach { it.previewsMega = previewsMega && it === pokemon }
        lastUpdate?.let(::apply)
    }

    /** As [setMegaPreview], for the player's Pokémon by nickname, as the turn's Mega switch does */
    fun setMegaPreview(name: String?, previewsMega: Boolean) {
        val pokemon = myPokemon(name) ?: return
        if (previewsMega || pokemon.previewsMega) setMegaPreview(pokemon, previewsMega)
    }

    /**
     * The weather or terrain the ability of a Mega shown before it evolves sets (Mega Charizard Y's Drought), with
     * that Mega's name: the player's over the opponent's when both do
     */
    val megaFieldEffect: MegaFieldEffect?
        get() = (foes + mine).filter { it.previewsMega && it.canMegaEvolve }.mapNotNull { pokemon ->
            val ability = pokemon.state.resolvedAbility
            val weather = ability.weatherSetOnField(isActive = true)
            val terrain = ability.terrainSetOnField(isActive = true)
            if (weather == null && terrain == null) null
            else MegaFieldEffect(pokemon.state.form.value, ability, weather, terrain)
        }.lastOrNull()

    /** The field's conditions with the weather or terrain of a Mega shown before it evolves, see [megaFieldEffect] */
    val fieldConditions: CalcConditions
        get() {
            val effect = megaFieldEffect ?: return conditions
            return conditions.copy(weather = effect.weather ?: conditions.weather, terrain = effect.terrain ?: conditions.terrain)
        }

    private data class Update(
        val state: ShowdownBattleState,
        val mySide: String,
        val opponentName: String?,
        val opponentSheet: List<TeamSheetPokemon>,
    )

    private var itemNames: (String) -> String? = { null }

    /** The names of the items the calc doesn't know (with no effect on the damage), by their Showdown ids */
    fun onItemNamesLoaded(names: (String) -> String?) {
        itemNames = names
        lastUpdate?.let(::apply)
    }

    fun onPresetSetsLoaded(sets: PresetSets) {
        presetSets = sets
        foes.filter { it.spreadSource == SpreadSource.UNKNOWN }.forEach { it.isFilled = false }
        lastUpdate?.let(::apply)
    }

    /** The sets of the team the player searched with, for their exact nature and stat points */
    fun onTeamLoaded(pokemon: List<Pokemon>) {
        teamSets = pokemon
        mine.filter { it.spreadSource != SpreadSource.TEAM }.forEach { it.isFilled = false }
        lastUpdate?.let(::apply)
    }

    fun update(state: ShowdownBattleState, mySide: String?, opponentName: String?) {
        val side = mySide ?: return
        val opponentSheet = state.sheets[otherSide(side)].orEmpty()
        apply(Update(state, side, opponentName, opponentSheet))
    }

    private fun apply(update: Update) {
        lastUpdate = update
        val (state, mySide, opponentName, opponentSheet) = update
        val foeSide = otherSide(mySide)
        val field = state.field
        myVolatiles = fieldPokemonByName(field, mySide)
        foeVolatiles = fieldPokemonByName(field, foeSide)

        state.request?.side?.pokemon?.let { requested ->
            val updated = requested.map { pokemon ->
                val calcPokemon = mine.find { it.key == pokemon.name }
                    ?: BattleCalcPokemon(isMine = true, key = pokemon.name, baseSpecies = baseSpeciesOf(pokemon.species), presetSetsOf = { presetSets.of(it) })
                syncMine(calcPokemon, pokemon, myVolatiles[pokemon.name])
                calcPokemon
            }
            if (updated != mine.toList()) {
                mine.clear()
                mine.addAll(updated)
            }
            val megaUsed = requested.any { isMegaForm(PokemonName(myVolatiles[it.name]?.species ?: it.species)) }
            mine.forEach { it.isMegaUsedBySide = megaUsed }
        }

        val foeTeam = state.teams[foeSide].orEmpty()
        val foeMegaUsed = foeTeam.any { isMegaForm(PokemonName(it.species.removeSuffix("-*"))) } ||
            foeVolatiles.values.any { isMegaForm(PokemonName(it.species)) }
        val updatedFoes = foeTeam.mapIndexed { index, pokemon ->
            val species = pokemon.species.removeSuffix("-*")
            val base = baseSpeciesOf(species)
            val calcPokemon = foes.getOrNull(index)?.takeIf { it.baseSpecies == base }
                ?: BattleCalcPokemon(isMine = false, key = index.toString(), baseSpecies = base, presetSetsOf = { presetSets.of(it) })
            val onField = pokemon.name?.let { foeVolatiles[it] }
            calcPokemon.isMegaUsedBySide = foeMegaUsed
            syncFoe(calcPokemon, pokemon, opponentSheet.sheetOf(pokemon.species), onField, opponentName)
            calcPokemon
        }
        if (updatedFoes != foes.toList()) {
            foes.clear()
            foes.addAll(updatedFoes)
        }

        val fromBattle = conditionsOf(state.conditions, mySide, foeSide)
        if (fromBattle != battleConditions) {
            // the battle changed them: what the player changed no longer applies
            conditions = fromBattle.copy(
                mySide = fromBattle.mySide.copy(hasHelpingHand = conditions.mySide.hasHelpingHand),
                foeSide = fromBattle.foeSide.copy(hasHelpingHand = conditions.foeSide.hasHelpingHand),
            )
            battleConditions = fromBattle
        }
    }

    fun updateConditions(newConditions: CalcConditions) {
        conditions = newConditions
    }

    private fun syncMine(calcPokemon: BattleCalcPokemon, pokemon: RequestPokemon, onField: FieldPokemon?) {
        calcPokemon.name = pokemon.name
        calcPokemon.isActive = pokemon.isActive && !pokemon.isFainted
        calcPokemon.isFainted = pokemon.isFainted
        calcPokemon.isRevealed = true
        calcPokemon.hpFraction = pokemon.maxHp?.takeIf { it > 0 }?.let { pokemon.currentHp.toFloat() / it } ?: 0f
        val battleSpecies = onField?.species ?: pokemon.species
        calcPokemon.species = battleSpecies
        val item = pokemon.item.ifEmpty { null }?.let { itemDisplayName(it, itemNames) }.orEmpty()
        val ability = pokemon.ability.ifEmpty { null }?.let(::abilityDisplayName)
        val moves = pokemon.moves.map(::moveDisplayName)
        if (!calcPokemon.isFilled) {
            val teamSet = teamSets.find { PokemonName(pokemon.species).baseMatches(it.name) }
            val (nature, statPoints, source) = when {
                teamSet != null -> Triple(teamSet.nature ?: Nature.SERIOUS, teamSet.evs, SpreadSource.TEAM)
                else -> deduceSpread(PokemonName(battleSpecies), pokemon)
                    ?.let { (nature, statPoints) -> Triple(nature, statPoints, SpreadSource.DEDUCED) }
                    ?: Triple(Nature.SERIOUS, PokeStats.default(0), SpreadSource.UNKNOWN)
            }
            calcPokemon.state.fillFrom(
                pokemonOf(calcPokemon.baseSpecies, nature, statPoints, item, ability, moves)
            )
            calcPokemon.spreadSource = source
            calcPokemon.presetName = null
            calcPokemon.applied = null
            calcPokemon.isFilled = true
        }
        calcPokemon.knownFacts = emptyList()
        val form = formOf(calcPokemon, battleSpecies)
        applyFacts(
            calcPokemon,
            BattleFacts(
                form = form,
                item = item,
                ability = ability.takeUnless { isMegaForm(form) },
                moves = moves,
                hpPercent = (calcPokemon.hpFraction * 100).roundToInt(),
                exactHp = pokemon.currentHp,
                maxHp = pokemon.maxHp,
                status = statusOf(pokemon.status),
                boosts = boostsOf(onField),
            )
        )
    }

    private fun syncFoe(
        calcPokemon: BattleCalcPokemon,
        pokemon: TeamPokemon,
        sheet: TeamSheetPokemon?,
        onField: FieldPokemon?,
        opponentName: String?,
    ) {
        calcPokemon.name = pokemon.name
        calcPokemon.isActive = pokemon.isActive
        calcPokemon.isFainted = pokemon.isFainted
        calcPokemon.isRevealed = pokemon.isRevealed
        calcPokemon.hpFraction = pokemon.hpFraction
        val battleSpecies = onField?.species ?: pokemon.species.removeSuffix("-*")
        calcPokemon.species = battleSpecies
        calcPokemon.knownNature = sheet?.nature?.let { name -> Nature.entries.find { it.name.equals(name, ignoreCase = true) } }
        // what it revealed was an Illusion's: filled again without it
        val isDisproved = calcPokemon.applied?.let { applied ->
            applied.item != null && pokemon.item == null && sheet?.item == null ||
                applied.ability != null && pokemon.ability == null && sheet?.ability == null ||
                applied.moves != null && pokemon.moves.isEmpty() && sheet?.moves.isNullOrEmpty()
        } == true
        if (!calcPokemon.isFilled || isDisproved) {
            fillFoe(calcPokemon, sheet, memory.spreadOf(opponentName, calcPokemon.baseSpecies))
        }
        val item = when {
            pokemon.isItemUsed -> ""
            // the battle's first: it may have got another one since the sheet (Trick)
            else -> pokemon.item ?: sheet?.item
        }
        val ability = pokemon.ability ?: sheet?.ability
        val moves = sheet?.moves?.takeIf { it.isNotEmpty() }
            ?: pokemon.moves.takeIf { it.isNotEmpty() }?.let { revealed ->
                (revealed + calcPokemon.presetMoves.filter { move -> revealed.none { MoveName(it).matches(MoveName(move)) } })
                    .take(MAX_MOVES)
            }
        calcPokemon.knownFacts = listOfNotNull(
            item?.let { if (it.isEmpty()) "No item (${pokemon.item ?: "used"})" else it },
            megaAbilityOf(battleSpecies) ?: ability,
            (if (sheet != null) "Open team sheet" else null),
        )
        val form = formOf(calcPokemon, battleSpecies)
        applyFacts(
            calcPokemon,
            BattleFacts(
                form = form,
                item = item,
                ability = ability.takeUnless { isMegaForm(form) },
                moves = moves,
                hpPercent = (pokemon.hpFraction * 100).roundToInt().let { if (it == 0 && !pokemon.isFainted) 1 else it },
                exactHp = null,
                maxHp = null,
                status = statusOf(pokemon.status),
                boosts = boostsOf(onField),
            )
        )
    }

    // its form in the battle, or its Mega when shown before it evolves
    private fun formOf(calcPokemon: BattleCalcPokemon, battleSpecies: String): PokemonName {
        if (calcPokemon.previewsMega && !calcPokemon.canMegaEvolve) calcPokemon.previewsMega = false
        return calcPokemon.state.megaFormOfItem?.takeIf { calcPokemon.previewsMega } ?: PokemonName(battleSpecies)
    }

    private fun fillFoe(calcPokemon: BattleCalcPokemon, sheet: TeamSheetPokemon?, remembered: AssumedSpread?) {
        val preset = presetSets.of(calcPokemon.baseSpecies).let { sets ->
            remembered?.presetName?.let { name -> sets.find { it.name == name } } ?: sets.firstOrNull()
        }
        val nature = calcPokemon.knownNature ?: remembered?.nature ?: preset?.nature ?: Nature.SERIOUS
        val statPoints = remembered?.statPoints?.toPokeStats() ?: preset?.statPoints ?: PokeStats.default(0)
        calcPokemon.presetMoves = preset?.moves?.map { it.value }.orEmpty()
        calcPokemon.state.fillFrom(
            pokemonOf(
                calcPokemon.baseSpecies,
                nature,
                statPoints,
                item = remembered?.item ?: preset?.item?.value.orEmpty(),
                ability = preset?.ability?.value,
                moves = calcPokemon.presetMoves,
            )
        )
        calcPokemon.spreadSource = remembered?.source ?: if (preset != null) SpreadSource.PRESET else SpreadSource.UNKNOWN
        calcPokemon.presetName = remembered?.presetName ?: preset?.name.takeIf { remembered == null }
        calcPokemon.applied = null
        calcPokemon.isFilled = true
    }

    /** The preset sets of an opponent's Pokémon, whose nature and stat points can be assumed */
    fun presetsOf(pokemon: BattleCalcPokemon): List<PresetSet> = presetSets.of(pokemon.baseSpecies)

    /**
     * Assumes the nature and stat points of a preset set for an opponent's Pokémon, its known nature, item and moves
     * kept
     */
    fun assumePreset(pokemon: BattleCalcPokemon, preset: PresetSet) {
        pokemon.state.nature = presetNature(pokemon, preset)
        STATS.forEach { pokemon.state.setStatPoints(it, preset.statPoints.get(it)) }
        pokemon.spreadSource = SpreadSource.PRESET
        pokemon.presetName = preset.name
        remember(pokemon)
    }

    private fun presetNature(pokemon: BattleCalcPokemon, preset: PresetSet) =
        pokemon.knownNature ?: preset.nature.takeUnless { it.isNeutral } ?: Nature.SERIOUS

    /** Keeps what the player changed of an opponent's Pokémon's set for the next games against this opponent */
    fun onSpreadEdited(pokemon: BattleCalcPokemon) {
        val preset = presetsOf(pokemon).find { it.name == pokemon.presetName }
        val isPreset = preset != null && pokemon.state.nature == presetNature(pokemon, preset) &&
            STATS.all { pokemon.state.getStatPoints(it) == preset.statPoints.get(it) }
        if (!isPreset) {
            pokemon.spreadSource = SpreadSource.CUSTOM
            pokemon.presetName = null
        }
        remember(pokemon)
    }

    private fun remember(pokemon: BattleCalcPokemon) {
        if (pokemon.isMine) return
        memory.remember(
            lastUpdate?.opponentName,
            pokemon.baseSpecies,
            AssumedSpread(
                nature = pokemon.state.nature,
                statPoints = STATS.associateWith { pokemon.state.getStatPoints(it) },
                presetName = pokemon.presetName,
                source = pokemon.spreadSource,
                item = pokemon.state.item.takeIf { pokemon.applied?.item == null },
            ),
        )
    }

    /**
     * The result of the move at [moveIndex] of [user] against [target], with the field as it is between them: their
     * sides' conditions, the abilities of their allies on the field (Friend Guard, Battery...)
     */
    fun result(user: BattleCalcPokemon, target: BattleCalcPokemon, moveIndex: Int): DamageCalcResult =
        calcMoveResult(user.state, target.state, moveIndex, battlefield(user, target, user.state.championsMove(moveIndex)))

    /** The index in the calc state of [user]'s move named [moveName], -1 if it doesn't have it */
    fun moveIndexOf(user: BattleCalcPokemon, moveName: String): Int =
        user.state.moves.indexOfFirst { it.isNotBlank() && MoveName(it).matches(MoveName(moveName)) }

    /** The player's Pokémon by nickname */
    fun myPokemon(name: String?): BattleCalcPokemon? = mine.find { it.key == name }

    /** The opponent's Pokémon on the field at a position, e.g. `p2a` */
    fun foeAt(name: String?): BattleCalcPokemon? = foes.find { name != null && it.name == name }

    /** The field between [user] and [target], seen from [user]'s side */
    fun battlefield(user: BattleCalcPokemon, target: BattleCalcPokemon, move: Move?): Battlefield {
        val userConditions = if (user.isMine) conditions.mySide else conditions.foeSide
        val targetConditions = if (target.isMine) conditions.mySide else conditions.foeSide
        val userAllies = (if (user.isMine) mine else foes).filter { it.isActive && it !== user }
        val targetAllies = (if (target.isMine) mine else foes).filter { it.isActive && it !== target }
        val userVolatiles = volatilesOf(user)
        val targetVolatiles = volatilesOf(target)
        val actives = (mine + foes).filter { it.isActive }
        val field = fieldConditions
        return Battlefield(
            format = if (move != null && move.isSpread && spreadTargets(user, move) <= 1) BattleFormat.SINGLES else BattleFormat.DOUBLES,
            weather = field.weather,
            terrain = field.terrain,
            isGravity = field.isGravity,
            isFairyAura = actives.any { it.state.resolvedAbility == Ability.FAIRY_AURA },
            attackerSide = SideConditions(
                hasReflect = userConditions.hasReflect,
                hasLightScreen = userConditions.hasLightScreen,
                hasAuroraVeil = userConditions.hasAuroraVeil,
                hasHelpingHand = userConditions.hasHelpingHand,
                hasBattery = userAllies.any { it.state.resolvedAbility == Ability.BATTERY },
                hasPowerSpot = userAllies.any { it.state.resolvedAbility == Ability.POWER_SPOT },
                hasAllySteelySpirit = userAllies.any { it.state.resolvedAbility == Ability.STEELY_SPIRIT },
                isCharged = "Charge" in userVolatiles,
                hasFlashFireBoost = "Flash Fire" in userVolatiles,
            ),
            defenderSide = SideConditions(
                hasReflect = targetConditions.hasReflect,
                hasLightScreen = targetConditions.hasLightScreen,
                hasAuroraVeil = targetConditions.hasAuroraVeil,
                hasFriendGuard = targetAllies.any { it.state.resolvedAbility == Ability.FRIEND_GUARD },
                spikesLayers = targetConditions.spikesLayers,
                hasStealthRock = targetConditions.hasStealthRock,
                isLeechSeeded = "Leech Seed" in targetVolatiles,
                isSaltCured = "Salt Cure" in targetVolatiles,
                hasAquaRing = "Aqua Ring" in targetVolatiles,
                isIngrained = "Ingrain" in targetVolatiles,
            ),
        )
    }

    // the Pokémon a spread move hits: the user's foes on the field, its ally too for a move hitting all of them
    // (Earthquake). A spread move hitting a single one isn't weakened
    private fun spreadTargets(user: BattleCalcPokemon, move: Move): Int {
        val foesOfUser = (if (user.isMine) foes else mine).count { it.isActive && !it.isFainted }
        val hitsAlly = ALL_ADJACENT_MOVES.any { MoveName(it).matches(move.name) }
        val allies = if (hitsAlly) (if (user.isMine) mine else foes).count { it.isActive && !it.isFainted && it !== user } else 0
        return foesOfUser + allies
    }

    private fun volatilesOf(pokemon: BattleCalcPokemon): Set<String> {
        if (!pokemon.isActive) return emptySet()
        val byName = if (pokemon.isMine) myVolatiles else foeVolatiles
        return pokemon.name?.let { byName[it]?.volatiles }.orEmpty()
    }
}

/** Applies what changed in the battle since the last time, keeping what the player changed of the rest */
internal fun applyFacts(pokemon: BattleCalcPokemon, facts: BattleFacts) {
    val previous = pokemon.applied
    val state = pokemon.state
    val formChanged = previous == null || facts.form != previous.form
    if (facts.item != null && (previous == null || facts.item != previous.item)) state.item = facts.item
    if (formChanged) applyForm(state, facts.form)
    if (facts.ability != null && (formChanged || facts.ability != previous.ability)) state.ability = facts.ability
    if (facts.moves != null && (previous == null || facts.moves != previous.moves)) {
        facts.moves.take(MAX_MOVES).plus(List(MAX_MOVES) { "" }).take(MAX_MOVES).forEachIndexed(state::setMove)
    }
    val hpChanged = previous == null || facts.hpPercent != previous.hpPercent || facts.exactHp != previous.exactHp
    if (hpChanged || formChanged) {
        val exactHp = facts.exactHp
        if (exactHp != null && facts.maxHp != null && state.maxHp == facts.maxHp) state.setCurrentHp(exactHp)
        else state.setCurrentHpPercent(facts.hpPercent)
    }
    if (previous == null || facts.status != previous.status) state.status = facts.status
    if (previous == null || facts.boosts != previous.boosts) {
        STATS.filter { it != Stat.HP }.forEach { state.setBoost(it, facts.boosts[it] ?: 0) }
    }
    pokemon.applied = facts
}

// a form of the battle (a Mega Evolution, Aegislash's Blade Forme) as the calc's form of the Pokémon
private fun applyForm(state: DamageCalcPokemonState, target: PokemonName) {
    val forms = state.availableForms
    val form = forms.firstOrNull { isSameForm(it, target) } ?: forms.first()
    if (form == state.form) return
    when {
        state.megaFormOfItem == form -> state.setMegaEvolved(true)
        state.isMegaEvolved && form == forms.first() -> state.setMegaEvolved(false)
        else -> state.selectForm(form)
    }
}

private fun pokemonOf(
    species: PokemonName,
    nature: Nature,
    statPoints: PokeStats,
    item: String,
    ability: String?,
    moves: List<String>,
) = Pokemon(
    name = species,
    surname = null,
    gender = null,
    nature = nature,
    item = item.ifEmpty { null }?.let(::ItemName),
    shiny = false,
    happiness = 255,
    ability = ability?.let(::AbilityName),
    teraType = null,
    level = 50,
    moves = moves.filter { it.isNotBlank() }.map(::MoveName),
    ivs = PokeStats.default(31),
    evs = statPoints,
)

private fun Map<Stat, Int>.toPokeStats() = PokeStats(
    hp = this[Stat.HP] ?: 0,
    speed = this[Stat.SPEED] ?: 0,
    attack = this[Stat.ATTACK] ?: 0,
    specialAttack = this[Stat.SPECIAL_ATTACK] ?: 0,
    defense = this[Stat.DEFENSE] ?: 0,
    specialDefense = this[Stat.SPECIAL_DEFENSE] ?: 0,
)

private fun otherSide(side: String) = if (side == "p1") "p2" else "p1"

private fun fieldPokemonByName(field: Map<String, FieldPokemon>, side: String): Map<String, FieldPokemon> =
    field.filter { (position, pokemon) -> position.startsWith(side) && !pokemon.isFainted }.values.associateBy { it.name }

private val baseSpecies = mutableMapOf<String, PokemonName>()

/** The species a battle's species is a form of (Charizard for Charizard-Mega-Y), the one its sets are found by */
// the same form, as Showdown (Charizard-Mega-Y) and the calc (Mega Charizard Y) name it: the same words in another order
private fun isSameForm(form: PokemonName, other: PokemonName): Boolean =
    form.normalized == other.normalized || formWords(form) == formWords(other)

private fun formWords(form: PokemonName): Set<String> =
    form.value.lowercase().split('-', ' ').filter { it.isNotBlank() }.toSet()

// a Mega, Showdown's (Charizard-Mega-Y) or the calc's (Mega Charizard Y, which PokemonName.isMega misses)
internal fun isMegaForm(form: PokemonName): Boolean = form.isMega || ChampionsDex.speciesOrNull(form)?.megaStone != null

/** The ability of a Mega of the battle (Charizard-Mega-Y's Drought), not the one it had before; null if it isn't one */
internal fun megaAbilityOf(species: String): String? {
    val name = PokemonName(species)
    if (!isMegaForm(name)) return null
    val base = ChampionsDex.speciesOrNull(baseSpeciesOf(species)) ?: return null
    return ChampionsDex.formsOf(base).firstOrNull { isSameForm(it.name, name) }?.defaultAbility?.value
}

internal fun baseSpeciesOf(species: String): PokemonName = baseSpecies.getOrPut(species) {
    val name = PokemonName(species)
    ChampionsDex.pickableSpecies.firstOrNull { base -> ChampionsDex.formsOf(base).any { isSameForm(it.name, name) } }
        ?.name ?: name
}

// Showdown's ids (sitrusberry, heatwave) by the names the calc knows, which its normalizer doesn't match
private val ITEM_NAMES: Map<String, String> by lazy {
    (Item.entries.map { it.displayName } + ChampionsDex.allSpecies.mapNotNull { it.megaStone?.value })
        .associateBy(::showdownId)
}
private val ABILITY_NAMES: Map<String, String> by lazy {
    Ability.entries.filter { it != Ability.NO_ABILITY }.map { it.displayName }.associateBy(::showdownId)
}
private val MOVE_NAMES: Map<String, String> by lazy { ChampionsDex.allMoves.map { it.name.value }.associateBy(::showdownId) }

/** An item's name from its Showdown id: the calc's, else [otherNames]'s (the Pokédex's), else the id */
internal fun itemDisplayName(id: String, otherNames: (String) -> String? = { null }): String =
    ITEM_NAMES[showdownId(id)] ?: otherNames(id) ?: id

internal fun abilityDisplayName(id: String): String = ABILITY_NAMES[showdownId(id)] ?: id

internal fun moveDisplayName(id: String): String = MOVE_NAMES[showdownId(id)] ?: id

internal fun statusOf(status: String): Status = when (status) {
    "brn" -> Status.BURNED
    "par" -> Status.PARALYZED
    "psn" -> Status.POISONED
    "tox" -> Status.BADLY_POISONED
    "slp" -> Status.ASLEEP
    "frz" -> Status.FROZEN
    else -> Status.HEALTHY
}

private val BOOST_STATS = mapOf(
    "atk" to Stat.ATTACK,
    "def" to Stat.DEFENSE,
    "spa" to Stat.SPECIAL_ATTACK,
    "spd" to Stat.SPECIAL_DEFENSE,
    "spe" to Stat.SPEED,
)

private fun boostsOf(pokemon: FieldPokemon?): Map<Stat, Int> =
    pokemon?.boosts.orEmpty().mapNotNull { (stat, stage) -> BOOST_STATS[stat]?.let { it to stage } }.toMap()

internal fun conditionsOf(field: FieldState, mySide: String, foeSide: String): CalcConditions {
    fun sideOf(side: String) = field.side(side).let { state ->
        CalcSideConditions(
            hasReflect = state.has("Reflect"),
            hasLightScreen = state.has("Light Screen"),
            hasAuroraVeil = state.has("Aurora Veil"),
            spikesLayers = state.spikesLayers,
            hasStealthRock = state.has("Stealth Rock"),
        )
    }
    return CalcConditions(
        weather = when (field.weather) {
            "SunnyDay", "DesolateLand" -> Weather.SUN
            "RainDance", "PrimordialSea" -> Weather.RAIN
            "Sandstorm" -> Weather.SAND
            "Snowscape", "Snow" -> Weather.SNOW
            "Hail" -> Weather.HAIL
            else -> Weather.NONE
        },
        terrain = when (field.terrain) {
            "Electric Terrain" -> Terrain.ELECTRIC
            "Grassy Terrain" -> Terrain.GRASSY
            "Misty Terrain" -> Terrain.MISTY
            "Psychic Terrain" -> Terrain.PSYCHIC
            else -> Terrain.NONE
        },
        isGravity = "Gravity" in field.fieldConditions,
        mySide = sideOf(mySide),
        foeSide = sideOf(foeSide),
    )
}

/**
 * The nature and stat points giving a Pokémon the stats Showdown's request says it has (its HP from its condition):
 * those using all the stat points first, then a nature changing its stats rather than a neutral one. Null when none
 * does (a species unknown to Champions)
 */
internal fun deduceSpread(species: PokemonName, pokemon: RequestPokemon): Pair<Nature, PokeStats>? {
    val baseStats = ChampionsDex.speciesOrNull(species)?.baseStats ?: return null
    val maxHp = pokemon.maxHp ?: return null
    val stats = pokemon.stats
    val targets = mapOf(
        Stat.HP to maxHp,
        Stat.ATTACK to stats["atk"],
        Stat.DEFENSE to stats["def"],
        Stat.SPECIAL_ATTACK to stats["spa"],
        Stat.SPECIAL_DEFENSE to stats["spd"],
        Stat.SPEED to stats["spe"],
    )
    if (targets.values.any { it == null }) return null
    val natures = Nature.entries.filterNot { it.isNeutral } + Nature.SERIOUS
    val candidates = natures.mapNotNull { nature ->
        val points = STATS.associateWith { stat ->
            (0..MAX_STAT_POINTS_PER_STAT).firstOrNull { points ->
                PokeStats.compute(baseStats, PokeStats.default(0).with(stat, points), nature).get(stat) == targets[stat]
            } ?: return@mapNotNull null
        }
        val total = points.values.sum()
        if (total > MAX_TOTAL_STAT_POINTS) null else Triple(nature, points.toPokeStats(), total)
    }
    return candidates
        .sortedWith(compareByDescending<Triple<Nature, PokeStats, Int>> { it.third }.thenBy { it.first.isNeutral })
        .firstOrNull()?.let { (nature, points) -> nature to points }
}

private fun PokeStats.with(stat: Stat, value: Int) = when (stat) {
    Stat.HP -> copy(hp = value)
    Stat.ATTACK -> copy(attack = value)
    Stat.DEFENSE -> copy(defense = value)
    Stat.SPECIAL_ATTACK -> copy(specialAttack = value)
    Stat.SPECIAL_DEFENSE -> copy(specialDefense = value)
    Stat.SPEED -> copy(speed = value)
}

// the spread moves hitting the user's ally too, whose damage is weakened with a single foe left as long as the ally is
private val ALL_ADJACENT_MOVES = listOf(
    "Earthquake", "Bulldoze", "Surf", "Discharge", "Lava Plume", "Boomburst", "Explosion", "Self-Destruct",
    "Sludge Wave", "Parabolic Charge", "Magnitude", "Petal Blizzard", "Searing Shot", "Mind Blown", "Misty Explosion",
    "Teeter Dance",
)
