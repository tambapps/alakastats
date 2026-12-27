package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.displayNameOf
import com.tambapps.pokemon.alakastats.domain.model.getPlayers
import com.tambapps.pokemon.alakastats.ui.composables.rememberPokedex
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite

/**
 * The moves each Pokémon used in a manual replay, e.g. read from a video: the replays of Showdown can be watched
 * instead. Nothing when none is known
 */
@Composable
internal fun MovesUsedButton(team: Teamlytics, replay: ReplayAnalytics, modifier: Modifier = Modifier) {
    if (!replay.isManual || replay.players.all { player -> player.movesUsage.values.all { it.isEmpty() } }) return
    var showDialog by remember { mutableStateOf(false) }
    OutlinedButton(modifier = modifier, onClick = { showDialog = true }) {
        Text("Moves used")
    }
    if (showDialog) {
        val (you, opponent) = team.getPlayers(replay)
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Moves used") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    PlayerMovesUsed("You", you)
                    Spacer(Modifier.height(16.dp))
                    PlayerMovesUsed("Opponent", opponent)
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun PlayerMovesUsed(title: String, player: Player) {
    val pokedex = rememberPokedex()
    Text(title, style = MaterialTheme.typography.titleMedium)
    // those brought first, in their order, the leads first
    val pokemons = (player.selection + player.movesUsage.keys).distinct()
        .filter { !player.movesUsage[it].isNullOrEmpty() }
    if (pokemons.isEmpty()) {
        Text(
            "No move known",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    for (pokemon in pokemons) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PokemonSprite(pokemon, Modifier.size(48.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(pokemon.pretty, style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // the most used first
                    player.movesUsage.getValue(pokemon).entries.sortedByDescending { it.value }.forEach { (move, count) ->
                        Text(
                            "${pokedex.displayNameOf(move)} ×$count",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
