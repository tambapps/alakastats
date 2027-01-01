package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.ui.composables.CopyReplayUrlsButton
import com.tambapps.pokemon.alakastats.ui.composables.LOOSE_COLOR
import com.tambapps.pokemon.alakastats.ui.composables.WIN_COLOR
import com.tambapps.pokemon.alakastats.ui.composables.hideKeyboardOnTap
import com.tambapps.pokemon.alakastats.ui.screen.showdownreplays.TeamChoice

/**
 * On the battle's end: where the saving of its replay is at, the previous games' of its best-of set before it. Each
 * replay's link can be copied, and those saved without a team (the app didn't know the team played with) can be added
 * to one
 */
@Composable
internal fun BattleReplays(viewModel: PlayBattleViewModel, modifier: Modifier = Modifier) {
    val replays = viewModel.replays
    if (replays.isEmpty()) return
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (game in replays) GameReplayRow(viewModel, game, showNumber = replays.size > 1 || game.bestOf != null)
        if (replays.any { it.save is ReplaySave.Saved }) {
            Text(
                "The app doesn't know the team you played with: the app restarted, or the battle wasn't searched from here",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(onClick = viewModel::askTeam) {
                Text(if (replays.count { it.save is ReplaySave.Saved } > 1) "Add the replays to a team" else "Add the replay to a team")
            }
        }
    }
    TeamPicker(viewModel)
    NotesDialog(viewModel)
}

/** The notes of a game's replay added to its team, as the team's replays have, written right after the game */
@Composable
private fun NotesDialog(viewModel: PlayBattleViewModel) {
    val game = viewModel.notesGame ?: return
    val teamName = (game.save as? ReplaySave.Added)?.teamName
    val isBusy = viewModel.isNotesBusy
    AlertDialog(
        onDismissRequest = { if (!isBusy) viewModel.closeNotes() },
        modifier = Modifier.hideKeyboardOnTap(),
        title = { Text(game.bestOf?.let { "Notes on game ${it.number}" } ?: "Notes on the game") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                teamName?.let {
                    Text(
                        "Saved with the replay in $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = viewModel.notesText,
                    onValueChange = { viewModel.notesText = it },
                    enabled = !isBusy,
                    placeholder = { Text("What went well, what to change…") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                viewModel.notesError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = viewModel::saveNotes, enabled = !isBusy) {
                if (isBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = viewModel::closeNotes, enabled = !isBusy) { Text("Cancel") } },
    )
}

@Composable
private fun GameReplayRow(viewModel: PlayBattleViewModel, game: GameReplay, showNumber: Boolean) {
    val save = game.save
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showNumber) {
            // green for a game won, red for one lost
            val outcomeColor = when (game.hasWon) {
                true -> WIN_COLOR
                false -> LOOSE_COLOR
                null -> MaterialTheme.colorScheme.onSurface
            }
            Text(game.bestOf?.let { "Game ${it.number}" } ?: "Replay", fontWeight = FontWeight.Bold, color = outcomeColor)
        }
        if (save is ReplaySave.Saving || save is ReplaySave.Adding) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        val (text, color) = when (save) {
            ReplaySave.Saving -> "Saving the replay on Showdown…" to MaterialTheme.colorScheme.onSurface
            is ReplaySave.Adding -> "Adding the replay to ${save.teamName}…" to MaterialTheme.colorScheme.onSurface
            is ReplaySave.Added ->
                (if (save.wasAlreadyIn) "The replay is in ${save.teamName}" else "Replay added to ${save.teamName}") to WIN_COLOR
            is ReplaySave.Saved -> "Replay saved on Showdown" to MaterialTheme.colorScheme.onSurface
            is ReplaySave.AddFailed -> save.message to MaterialTheme.colorScheme.error
            is ReplaySave.SaveFailed -> save.message to MaterialTheme.colorScheme.error
        }
        Text(text, color = color, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
        save.replayUrl?.let { url -> CopyReplayUrlsButton(urls = { listOf(url) }) }
        if (save is ReplaySave.Added) {
            FilledTonalButton(onClick = { viewModel.openNotes(game) }) {
                Text(if (game.roomId in viewModel.notedRooms) "Edit notes" else "Notes")
            }
        }
        if (viewModel.canRetry(game)) TextButton(onClick = { viewModel.retry(game) }) { Text("Retry") }
    }
}

@Composable
private fun TeamPicker(viewModel: PlayBattleViewModel) {
    val teams = viewModel.teamsToPick ?: return
    AlertDialog(
        onDismissRequest = viewModel::dismissTeamPicker,
        title = { Text("Add the replay to a team") },
        text = {
            if (teams.isEmpty()) {
                Text("No team yet: create one in Teams first")
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(teams, key = { it.id.toString() }) { team ->
                        TeamChoice(team = team, onClick = { viewModel.addReplaysTo(team) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = viewModel::dismissTeamPicker) { Text("Cancel") } },
    )
}
