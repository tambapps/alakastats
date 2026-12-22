package com.tambapps.pokemon.alakastats.ui.screen.play

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.close
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.DamageCalc
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.DamageCalcBattle
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.DamageCalcPokemonState
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.DamageCalcViewModel
import org.jetbrains.compose.resources.painterResource

/** The full damage calc opened on two Pokémon of the battle */
data class FullCalcRequest(val attacker: BattleCalcPokemon, val defender: BattleCalcPokemon, val moveIndex: Int = 0)

/**
 * The full damage calc on two Pokémon of the battle, filled from what the battle knows of them and of the field: the
 * player sees and sets everything there, the opponent's stat points first, which the battle never tells. What they
 * change of an opponent's Pokémon stays for the next calcs against this opponent.
 *
 * Its Pokémon are picked among the battle's, as they are in it: the player's in a row (a column on desktop) of buttons,
 * the opponent's in the Pokémon's field, which suggests them alone
 * @param timer the battle's timer, shown in the title row
 */
@Composable
fun FullCalcDialog(calc: BattleCalc, request: FullCalcRequest, onDismiss: () -> Unit, timer: @Composable () -> Unit) {
    val viewModel = remember(request) {
        DamageCalcViewModel().apply {
            loadBattle(
                attacker = request.attacker.state,
                defender = request.defender.state,
                field = calc.battlefield(request.attacker, request.defender, request.attacker.state.championsMove(request.moveIndex)),
                moveIndex = request.moveIndex,
            )
        }
    }
    val battlePokemonOf: (DamageCalcPokemonState) -> BattleCalcPokemon? = { state -> (calc.mine + calc.foes).find { it.state === state } }
    val battle = DamageCalcBattle(
        myPokemon = calc.mine.filterNot { it.isFainted }.map { it.state },
        opponentPokemon = calc.foes.map { it.state },
        pick = { side, state ->
            viewModel.loadBattlePokemon(side, state) { attacker, defender ->
                val attackerPokemon = battlePokemonOf(attacker)
                val defenderPokemon = battlePokemonOf(defender)
                if (attackerPokemon != null && defenderPokemon != null) calc.battlefield(attackerPokemon, defenderPokemon, null)
                else viewModel.field
            }
        },
    )
    DisposableEffect(request) {
        onDispose {
            // the opponent's sets changed here are the ones assumed from now on
            calc.foes.forEach(calc::onSpreadEdited)
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeContentPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val attacker = battlePokemonOf(viewModel.attacker)?.displayName ?: viewModel.attacker.name.value
                val defender = battlePokemonOf(viewModel.defender)?.displayName ?: viewModel.defender.name.value
                Text(
                    "$attacker vs $defender",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                timer()
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(Res.drawable.close), contentDescription = "Close", modifier = Modifier.size(24.dp))
                }
            }
            DamageCalc(viewModel, Modifier.weight(1f).fillMaxWidth(), battle = battle)
        }
    }
}
