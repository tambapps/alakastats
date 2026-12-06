package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambapps.pokemon.Gender
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.PresetSets
import com.tambapps.pokemon.alakastats.domain.repository.PresetSetRepository
import kotlinx.coroutines.launch
import com.tambapps.pokemon.champions.data.Ability
import com.tambapps.pokemon.alakastats.ui.util.VoidSignal
import com.tambapps.pokemon.champions.data.ChampionsCalcException
import com.tambapps.pokemon.champions.data.MoveCategory
import com.tambapps.pokemon.champions.engine.BattleFormat
import com.tambapps.pokemon.champions.engine.Battlefield
import com.tambapps.pokemon.champions.engine.DamageCalculator
import com.tambapps.pokemon.champions.engine.Terrain
import com.tambapps.pokemon.champions.engine.Weather
import com.tambapps.pokemon.champions.engine.effectiveTypeOf
import com.tambapps.pokemon.champions.engine.terrainSetOnField
import com.tambapps.pokemon.champions.engine.weatherSetOnField

/**
 * @param presetSetRepository where the preset sets of the pokemon are loaded from, none without (e.g. in tests)
 * @param teamSetRepository where the sets of the teams saved on this device are loaded from, proposed after the preset
 * ones, none without
 */
class DamageCalcViewModel(
    presetSetRepository: PresetSetRepository? = null,
    teamSetRepository: PresetSetRepository? = null,
) : ViewModel() {

    // the preset sets of the species, empty until they're loaded
    var presetSets by mutableStateOf(PresetSets.EMPTY)
        private set
    // the sets of the teams saved on this device, empty until they're loaded
    var teamSets by mutableStateOf(PresetSets.EMPTY)
        private set

    var attacker by mutableStateOf(INITIAL_ATTACKER.toState())
        private set
    var defender by mutableStateOf(INITIAL_DEFENDER.toState())
        private set
    // the engine's model is used directly, as every UI state of the field is a valid Battlefield
    var field by mutableStateOf(Battlefield())
        private set
    // the move whose result is displayed and copied: the attacker's on mobile, either pokemon's on desktop
    var selectedMoveSide by mutableStateOf(DamageCalcSide.ATTACKER)
        private set
    var selectedMoveIndex by mutableIntStateOf(0)
    val scrollToTopSignal = VoidSignal()
    // abilities setting the weather/terrain on the field, like the source calculator (e.g. Drought -> Sun)
    // started over when the field is reset
    private var weatherSync = AbilityFieldSync(Weather.NONE)
    private var terrainSync = AbilityFieldSync(Terrain.NONE)
    // the Fairy Aura value last set manually, restored when no pokemon has Fairy Aura anymore (the source's lastManualField)
    private var manualFairyAura = false

    init {
        attacker.onAbilityChange = ::onAbilityChange
        defender.onAbilityChange = ::onAbilityChange
        attacker.onCommandedChange = ::keepDoublesWhenCommanded
        defender.onCommandedChange = ::keepDoublesWhenCommanded
        // read when needed, so that the pokemon get the sets once loaded. The preset ones first: picking a species applies
        // its first set
        attacker.presetSetsOf = { presetSets.of(it) + teamSets.of(it) }
        defender.presetSetsOf = { presetSets.of(it) + teamSets.of(it) }
        presetSetRepository?.let { repository ->
            viewModelScope.launch { repository.get().onRight(::onPresetSetsLoaded) }
        }
        teamSetRepository?.let { repository ->
            viewModelScope.launch { repository.get().onRight { teamSets = it } }
        }
        // like the source calculator when loading the pokemons
        onAbilityChange(attacker, isAbilityChange = true)
        onAbilityChange(defender, isAbilityChange = true)
    }

    /**
     * The calc opens with pokemon given their first preset set once the sets are loaded, unless the user changed them
     * meanwhile
     */
    internal fun onPresetSetsLoaded(sets: PresetSets) {
        presetSets = sets
        // either side, as they may have been swapped meanwhile
        for (pokemon in listOf(attacker, defender)) {
            if (pokemon.isStill(INITIAL_ATTACKER) || pokemon.isStill(INITIAL_DEFENDER)) {
                pokemon.presetSets.firstOrNull()?.let { pokemon.chooseSet(SetChoice.Preset(it)) }
            }
        }
    }

    /**
     * Change the field, as the user did on the Field page
     */
    fun updateField(newField: Battlefield) {
        if (newField.isFairyAura != field.isFairyAura) {
            manualFairyAura = newField.isFairyAura
        }
        field = if (isFormatLocked) newField.copy(format = BattleFormat.DOUBLES) else newField
    }

    /**
     * Whether the format stays on Doubles: a Dondozo is commanded, a doubles mechanic (its Tatsugiri being its ally)
     */
    val isFormatLocked: Boolean get() = attacker.isCommanded || defender.isCommanded

    private fun keepDoublesWhenCommanded() {
        if (isFormatLocked) field = field.copy(format = BattleFormat.DOUBLES)
    }

    /**
     * Whether a field condition was changed (see [resetField])
     */
    // this.field: in a getter, field is the property's backing field
    val hasFieldState: Boolean get() = this.field != resetFieldValue()

    /**
     * Reset the field's conditions (weather, terrain, Gravity, Fairy Aura and both sides' conditions), keeping the
     * format. What the pokemon's abilities set is set again (e.g. Drought's Sun), like when the calc opens
     */
    fun resetField() {
        weatherSync = AbilityFieldSync(Weather.NONE)
        terrainSync = AbilityFieldSync(Terrain.NONE)
        manualFairyAura = false
        field = Battlefield(format = field.format)
        onAbilityChange(attacker, isAbilityChange = true)
        onAbilityChange(defender, isAbilityChange = true)
    }

    // the field after a reset: as resetField sets it, the defender's weather/terrain winning over the attacker's
    private fun resetFieldValue(): Battlefield {
        fun <T> setOnField(set: (DamageCalcPokemonState) -> T?) = set(defender) ?: set(attacker)
        return Battlefield(
            format = field.format,
            weather = setOnField { it.resolvedAbility.weatherSetOnField(it.isAbilityActive) } ?: Weather.NONE,
            terrain = setOnField { it.resolvedAbility.terrainSetOnField(it.isAbilityActive) } ?: Terrain.NONE,
            isFairyAura = attacker.resolvedAbility == Ability.FAIRY_AURA || defender.resolvedAbility == Ability.FAIRY_AURA,
        )
    }

    private fun onAbilityChange(pokemon: DamageCalcPokemonState, isAbilityChange: Boolean) {
        val side = if (pokemon === attacker) 0 else 1
        val ability = pokemon.resolvedAbility
        field = field.copy(
            weather = weatherSync.onAbilityChange(field.weather, side, ability.weatherSetOnField(pokemon.isAbilityActive)),
            terrain = terrainSync.onAbilityChange(field.terrain, side, ability.terrainSetOnField(pokemon.isAbilityActive)),
        )
        if (isAbilityChange) {
            // like the source calculator's setIndependentField: Fairy Aura affects the whole field, so a pokemon
            // having it turns it on, and it's back to its manual value once no pokemon has it
            val hasFairyAura = attacker.resolvedAbility == Ability.FAIRY_AURA || defender.resolvedAbility == Ability.FAIRY_AURA
            field = field.copy(isFairyAura = hasFairyAura || manualFairyAura)
        }
    }

    // recomputed whenever an input of the calc changes
    val result: DamageCalcResult by derivedStateOf { resultOf(selectedMoveSide, selectedMoveIndex) }

    // every move of both pokemon, for the desktop layout. Only computed when read
    val moveResults: Map<DamageCalcSide, List<DamageCalcResult>> by derivedStateOf {
        DamageCalcSide.entries.associateWith { side ->
            pokemonState(side).moves.indices.map { index -> resultOf(side, index) }
        }
    }

    /**
     * Select the move whose result is displayed and copied
     */
    fun selectMove(side: DamageCalcSide, index: Int) {
        selectedMoveSide = side
        selectedMoveIndex = index
    }

    /**
     * The result of the move at [moveIndex] of the pokemon on [side], against the other pokemon
     */
    fun resultOf(side: DamageCalcSide, moveIndex: Int): DamageCalcResult {
        val user = pokemonState(side)
        val target = pokemonState(side.opponent)
        // the field as seen by the pokemon using the move: its own side is the attacker side
        val calcField = if (side == DamageCalcSide.ATTACKER) field
        else field.copy(attackerSide = field.defenderSide, defenderSide = field.attackerSide)
        val (userGender, targetGender) = rivalryGenders(user, target)
        val userPokemon = user.toBattlePokemon()?.copy(gender = userGender)
            ?: return DamageCalcResult.Error("${user.form.pretty} isn't a Champions Pokemon")
        val targetPokemon = target.toBattlePokemon()?.copy(gender = targetGender)
            ?: return DamageCalcResult.Error("${target.form.pretty} isn't a Champions Pokemon")
        val moveName = user.moves.getOrNull(moveIndex)?.takeIf { it.isNotBlank() }
            ?: return DamageCalcResult.Error("Select a move")
        val move = user.championsMove(moveIndex)
            ?: return DamageCalcResult.Error("$moveName isn't a Champions move")
        if (move.category == MoveCategory.STATUS) {
            return DamageCalcResult.Error("${move.name.value} is a status move")
        }
        return try {
            val damage = DamageCalculator.calculateMove(
                attacker = userPokemon,
                defender = targetPokemon,
                moveUse = user.moveUse(
                    index = moveIndex,
                    // Counter-like moves return the target's move, with the target's settings for it
                    counteredMove = target.moveUse(user.counteredMoveIndex(moveIndex)),
                )!!,
                field = calcField,
                hits = user.hitCount(moveIndex),
            )
            DamageCalcResult.Success(
                attacker = userPokemon,
                defender = targetPokemon,
                move = move,
                moveType = effectiveTypeOf(move, userPokemon, calcField),
                damage = damage,
            )
        } catch (e: ChampionsCalcException) {
            DamageCalcResult.Error(e.message ?: "Couldn't run the calc")
        }
    }

    /**
     * The genders of the pokemon using the move and its target. The source calculator's Rivalry setting relates the
     * Rivalry pokemon's gender to its target's, while the engine takes genders: genderless unless a Rivalry setting is
     * on (the user's one first, as only the user's Rivalry affects its damage)
     */
    private fun rivalryGenders(user: DamageCalcPokemonState, target: DamageCalcPokemonState): Pair<Gender, Gender> {
        val relation = listOf(user, target)
            .firstOrNull { it.resolvedAbility == Ability.RIVALRY && it.rivalry != RivalryRelation.OFF }
            ?.rivalry
        return when (relation) {
            RivalryRelation.SAME -> Gender.MALE to Gender.MALE
            RivalryRelation.OPPOSITE -> Gender.MALE to Gender.FEMALE
            RivalryRelation.OFF, null -> Gender.ASEXUAL to Gender.ASEXUAL
        }
    }

    fun pokemonState(side: DamageCalcSide) = when (side) {
        DamageCalcSide.ATTACKER -> attacker
        DamageCalcSide.DEFENDER -> defender
    }

    fun swap() {
        val previousAttacker = attacker
        attacker = defender
        defender = previousAttacker
        // side conditions follow the pokemon, as does what their ability set on the field
        field = field.copy(attackerSide = field.defenderSide, defenderSide = field.attackerSide)
        weatherSync.swapSides()
        terrainSync.swapSides()
        selectMove(DamageCalcSide.ATTACKER, 0)
    }
}

/**
 * A pokemon the calc opens with, until its first preset set is loaded
 */
private data class InitialPokemon(val name: PokemonName, val ability: String, val item: String, val moves: List<String>) {
    fun toState() = DamageCalcPokemonState(name, ability, item, moves)
}

private val INITIAL_ATTACKER = InitialPokemon(
    name = PokemonName("Aegislash"),
    ability = "Stance Change",
    item = "Spell Tag",
    moves = listOf("Poltergeist", "Shadow Sneak", "Iron Head", "Sacred Sword"),
)

private val INITIAL_DEFENDER = InitialPokemon(
    name = PokemonName("Incineroar"),
    ability = "Intimidate",
    item = "Sitrus Berry",
    moves = listOf("Fake Out", "Flare Blitz", "Knock Off", "Parting Shot"),
)

// whether the user didn't change it (its battle settings, e.g. boosts, not mattering)
private fun DamageCalcPokemonState.isStill(initial: InitialPokemon) =
    name.normalized == initial.name.normalized && form == formsOf(name).first() && ability == initial.ability && item == initial.item &&
        moves == initial.moves && nature == Nature.SERIOUS && totalStatPoints == 0
