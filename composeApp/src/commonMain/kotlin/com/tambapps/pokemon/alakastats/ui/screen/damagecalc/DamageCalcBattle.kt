package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
 * boosts, revealed set), and are picked rather than filled. The player's in a row or a column of buttons, as a team's,
 * the opponent's in the Pokémon's text field, which suggests them alone
 * @property myPokemon the player's Pokémon brought to the battle
 * @property opponentPokemon the opponent's Pokémon, all those team preview showed
 * @property pick puts the battle's Pokémon of a state on a side of the calc
 */
class DamageCalcBattle(
    val myPokemon: List<DamageCalcPokemonState>,
    val opponentPokemon: List<DamageCalcPokemonState>,
    val pick: (side: DamageCalcSide, state: DamageCalcPokemonState) -> Unit,
) {
    /** The opponent's Pokémon by the name the text field suggests */
    fun opponentNamed(name: String): DamageCalcPokemonState? = opponentPokemon.find { speciesName(it) == name }

    internal val opponentNames: List<String> get() = opponentPokemon.map(::speciesName).distinct()
}

// its species out of a Mega Evolution, as the calc names it, a Mega being a form picked apart
private fun speciesName(state: DamageCalcPokemonState): String {
    val base = state.availableForms.firstOrNull() ?: state.name
    return ChampionsDex.speciesOrNull(base)?.name?.value ?: base.value
}

/** The battle the damage calc is opened from, null for the calc on its own */
internal val LocalDamageCalcBattle = compositionLocalOf<DamageCalcBattle?> { null }

/** The opponent's Pokémon as suggestions of the Pokémon's text field */
@Composable
internal fun rememberOpponentCatalog(battle: DamageCalcBattle): SuggestionCatalog {
    val names = battle.opponentNames
    return remember(names) {
        SuggestionCatalog(values = names, suggestionLeadingContent = { PokemonSprite(PokemonName(it), Modifier.size(32.dp)) })
    }
}

/** A button putting one of the player's Pokémon of the battle on [side], highlighted while it is there */
@Composable
internal fun BattlePokemonButton(
    battle: DamageCalcBattle,
    pokemon: DamageCalcPokemonState,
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
                facingDirection = if (side == DamageCalcSide.ATTACKER) FacingDirection.RIGHT else FacingDirection.LEFT,
            )
        }
    }
}
