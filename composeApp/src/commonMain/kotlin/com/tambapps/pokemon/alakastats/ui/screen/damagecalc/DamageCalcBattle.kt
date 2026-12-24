package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.champions.data.ChampionsDex

/**
 * The damage calc opened from a battle: its Pokémon are the battle's, each keeping what the battle knows of it (HP,
 * boosts, revealed set), and are picked rather than filled, in rows of buttons (see [BattlePokemonRow]): both teams' for
 * each side on mobile, which shows a side at a time, the side's own team's on desktop, the player's being on the left.
 * The Pokémon's field suggests the others too
 * @property myPokemon the player's Pokémon brought to the battle, not fainted
 * @property opponentPokemon the opponent's Pokémon, all those team preview showed
 * @property remainingOpponentPokemon those of [opponentPokemon] that can still battle, which have a button
 * @property pick puts the battle's Pokémon of a state on a side of the calc
 */
class DamageCalcBattle(
    val myPokemon: List<DamageCalcPokemonState>,
    val opponentPokemon: List<DamageCalcPokemonState>,
    val remainingOpponentPokemon: List<DamageCalcPokemonState>,
    val pick: (side: DamageCalcSide, state: DamageCalcPokemonState) -> Unit,
) {
    /** The opponent's Pokémon by the name the mobile layout's dialog suggests */
    fun opponentNamed(name: String): DamageCalcPokemonState? = opponentPokemon.find { speciesName(it) == name }

    internal val opponentNames: List<String> get() = opponentPokemon.map(::speciesName).distinct()

    /** Both teams' Pokémon by the name the desktop layout's text field suggests */
    fun named(name: String): DamageCalcPokemonState? = (opponentPokemon + myPokemon).find { nameOf(it) == name }

    internal val names: List<String> get() = (opponentPokemon + myPokemon).map(::nameOf).distinct()

    /** The name of a Pokémon in the text field: its species, the player's told apart when the opponent has it too */
    internal fun nameOf(state: DamageCalcPokemonState): String {
        val name = speciesName(state)
        val isOpponents = opponentPokemon.any { it === state }
        return if (!isOpponents && name in opponentNames) name + MINE_SUFFIX else name
    }
}

private const val MINE_SUFFIX = " (yours)"

// its species out of a Mega Evolution, as the calc names it, a Mega being a form picked apart
private fun speciesName(state: DamageCalcPokemonState): String {
    val base = state.availableForms.firstOrNull() ?: state.name
    return ChampionsDex.speciesOrNull(base)?.name?.value ?: base.value
}

/** The battle the damage calc is opened from, null for the calc on its own */
internal val LocalDamageCalcBattle = compositionLocalOf<DamageCalcBattle?> { null }

/** The Pokémon of both teams as suggestions of the Pokémon's text field */
@Composable
internal fun rememberBattleCatalog(battle: DamageCalcBattle): SuggestionCatalog {
    val names = battle.names
    return remember(names) {
        SuggestionCatalog(
            values = names,
            suggestionLeadingContent = { PokemonSprite(PokemonName(it.removeSuffix(MINE_SUFFIX)), Modifier.size(32.dp)) },
        )
    }
}

/**
 * The buttons of the player's Pokémon ([isMine]) or the opponent's, putting one on [side]
 * @param current the Pokémon on [side]
 * @param maxButtonSize the size of the square buttons, narrower when they don't all fit, aligned on the side of the
 * field [side] is on. Null for them to share the whole width
 */
@Composable
internal fun BattlePokemonRow(
    battle: DamageCalcBattle,
    isMine: Boolean,
    current: DamageCalcPokemonState,
    side: DamageCalcSide,
    spriteSize: Dp,
    spacing: Dp,
    maxButtonSize: Dp? = null,
) {
    val alignment = if (side == DamageCalcSide.ATTACKER) Alignment.Start else Alignment.End
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing, alignment)) {
        (if (isMine) battle.myPokemon else battle.remainingOpponentPokemon).forEach { pokemon ->
            BattlePokemonButton(
                battle, pokemon, isMine, current, side, spriteSize,
                if (maxButtonSize == null) Modifier.weight(1f)
                else Modifier.weight(1f, fill = false).size(maxButtonSize),
            )
        }
    }
}

/**
 * A button putting a Pokémon of the battle on [side], highlighted while it is there. The player's Pokémon face right and
 * the opponent's left whatever the side, to tell the teams apart
 */
@Composable
private fun BattlePokemonButton(
    battle: DamageCalcBattle,
    pokemon: DamageCalcPokemonState,
    isMine: Boolean,
    current: DamageCalcPokemonState,
    side: DamageCalcSide,
    spriteSize: Dp,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        onClick = { battle.pick(side, pokemon) },
        border = if (pokemon === current) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else CardDefaults.outlinedCardBorder(),
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            PokemonSprite(
                pokemon.form,
                Modifier.size(spriteSize),
                facingDirection = if (isMine) FacingDirection.RIGHT else FacingDirection.LEFT,
            )
        }
    }
}
