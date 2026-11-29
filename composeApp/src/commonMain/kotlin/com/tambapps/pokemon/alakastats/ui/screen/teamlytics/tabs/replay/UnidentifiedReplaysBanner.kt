package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.add
import alakastats.composeapp.generated.resources.warning
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.composables.doneKeyboardActions
import com.tambapps.pokemon.alakastats.ui.composables.doneKeyboardOptions
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.rememberGuardedChange
import com.tambapps.pokemon.alakastats.ui.theme.defaultIconColor
import com.tambapps.pokemon.alakastats.ui.theme.warningColors
import org.jetbrains.compose.resources.painterResource

/**
 * Warns about the replays having no player of the team's Showdown names: the app can't tell which player is the team's,
 * so it takes the player 2 for it, maybe wrongly. In orange: the user should fix it, but it isn't an error
 */
@Composable
internal fun UnidentifiedReplaysBanner(viewModel: TeamReplayViewModel, modifier: Modifier = Modifier) {
    val count = viewModel.unidentifiedReplays.size
    if (count == 0) return
    val warningColors = MaterialTheme.colorScheme.warningColors
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = warningColors.container,
            contentColor = warningColors.onContainer,
        ),
    ) {
        Row(Modifier.padding(16.dp)) {
            WarningIcon(tint = warningColors.onContainer, size = 32.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (count == 1) "1 replay without the team's player" else "$count replays without the team's player",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "No player of ${if (count == 1) "it" else "them"} is among the team's Showdown names: the app " +
                            "can't tell which one is the team's, so ${if (count == 1) "its result" else "their results"}, " +
                            "the stats and the filters may be wrong",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { viewModel.updateShowOnlyUnidentified(!viewModel.isShowingOnlyUnidentified) },
                        colors = ButtonDefaults.textButtonColors(contentColor = warningColors.onContainer),
                    ) {
                        Text(if (viewModel.isShowingOnlyUnidentified) "Show all the replays" else "Show them")
                    }
                    EditSdNamesButton(viewModel, emphasized = true)
                }
            }
        }
    }
}

/** The warning's icon, e.g. on the replays whose team's player is unknown */
@Composable
internal fun WarningIcon(
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.warningColors.accent,
    size: Dp = 16.dp,
) {
    Icon(
        painter = painterResource(Res.drawable.warning),
        contentDescription = "Warning",
        tint = tint,
        modifier = modifier.size(size),
    )
}

/**
 * Opens the dialog editing the team's Showdown names. Nothing for a viewer of a shared team, who can't change them
 *
 * @param emphasized filled with the warning's color, as the main action of the unidentified replays' banner
 */
@Composable
internal fun EditSdNamesButton(viewModel: TeamReplayViewModel, modifier: Modifier = Modifier, emphasized: Boolean = false) {
    if (viewModel.isReadOnly) return
    val guardedChange = rememberGuardedChange()
    val onClick = { guardedChange { viewModel.showSdNamesDialog() } }
    if (emphasized) {
        val warningColors = MaterialTheme.colorScheme.warningColors
        Button(
            onClick = onClick,
            enabled = !viewModel.isLoading,
            modifier = modifier,
            colors = ButtonDefaults.buttonColors(
                containerColor = warningColors.button,
                contentColor = warningColors.onButton,
            ),
        ) {
            Text("Edit Showdown Names")
        }
    } else {
        OutlinedButton(onClick = onClick, enabled = !viewModel.isLoading, modifier = modifier) {
            Text("Edit Showdown Names")
        }
    }
}

/**
 * Edits the team's Showdown names, suggesting the players of the unidentified replays: one of them may be a name the
 * team played with
 */
@Composable
internal fun SdNamesDialog(viewModel: TeamReplayViewModel) {
    val snackBar = LocalSnackBar.current
    AlertDialog(
        onDismissRequest = viewModel::hideSdNamesDialog,
        title = { Text("Showdown Names") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "The names the team played with: in a replay, the player having one of them is the team's",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    viewModel.sdNamesDraft.forEach { name ->
                        FilterChip(
                            onClick = { viewModel.removeDraftSdName(name) },
                            label = { Text(name.value) },
                            selected = false,
                            trailingIcon = { Text("×", style = MaterialTheme.typography.labelLarge) },
                        )
                    }
                }
                if (viewModel.sdNamesDraft.isEmpty()) {
                    // it can't be saved: an error
                    Text(
                        "The team needs at least one name",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = viewModel.newSdNameInput,
                        onValueChange = { viewModel.newSdNameInput = it },
                        label = { Text("New name") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = doneKeyboardOptions,
                        keyboardActions = doneKeyboardActions(viewModel.canAddNewSdName, viewModel::addNewSdName),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedIconButton(onClick = viewModel::addNewSdName, enabled = viewModel.canAddNewSdName) {
                        Icon(
                            painter = painterResource(Res.drawable.add),
                            contentDescription = "Add Name",
                            tint = MaterialTheme.colorScheme.defaultIconColor,
                        )
                    }
                }

                val suggestions = viewModel.sdNameSuggestions
                if (suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text("Players of the unidentified replays", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { (name, replayCount) ->
                            SuggestionChip(
                                onClick = { viewModel.addDraftSdName(name) },
                                label = { Text("+ ${name.value} ($replayCount)") },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                val unidentifiedCount = viewModel.unidentifiedCountWithDraft
                if (unidentifiedCount == 0) {
                    Text("All the replays are identified", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WarningIcon()
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (unidentifiedCount == 1) "1 replay stays unidentified"
                            else "$unidentifiedCount replays stay unidentified",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.warningColors.accent,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { viewModel.saveSdNames(snackBar) },
                enabled = viewModel.sdNamesDraft.isNotEmpty(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::hideSdNamesDialog) {
                Text("Cancel")
            }
        },
    )
}
