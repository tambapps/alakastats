package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import com.tambapps.pokemon.Gender
import com.tambapps.pokemon.champions.data.Ability
import com.tambapps.pokemon.champions.data.ChampionsCalcException
import com.tambapps.pokemon.champions.data.MoveCategory
import com.tambapps.pokemon.champions.engine.Battlefield
import com.tambapps.pokemon.champions.engine.DamageCalculator
import com.tambapps.pokemon.champions.engine.effectiveTypeOf

/**
 * The result of the move at [moveIndex] of [user] against [target]: the damage calc's, wherever it's shown (the calc
 * screen, the battles of the Play section)
 *
 * @param field the field as seen by [user]: its own side is the attacker side
 */
fun calcMoveResult(
    user: DamageCalcPokemonState,
    target: DamageCalcPokemonState,
    moveIndex: Int,
    field: Battlefield,
): DamageCalcResult {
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
            field = field,
            hits = user.hitCount(moveIndex),
        )
        DamageCalcResult.Success(
            attacker = userPokemon,
            defender = targetPokemon,
            move = move,
            moveType = effectiveTypeOf(move, userPokemon, field),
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
