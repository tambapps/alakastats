@file:OptIn(ExperimentalMaterial3Api::class)

package com.tambapps.pokemon.alakastats.ui.screen.editteam

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.add
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import org.koin.compose.viewmodel.koinViewModel
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.SnackBar
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.composables.rememberDiscardChangesGuard
import com.tambapps.pokemon.alakastats.ui.composables.HideKeyboardButton
import com.tambapps.pokemon.alakastats.ui.composables.doneKeyboardOptions
import com.tambapps.pokemon.alakastats.ui.composables.keyboardAwarePadding
import com.tambapps.pokemon.alakastats.ui.composables.FormatSelector
import com.tambapps.pokemon.alakastats.ui.composables.PokepasteCard
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.defaultIconColor
import com.tambapps.pokemon.alakastats.util.isSdNameValid
import org.jetbrains.compose.resources.painterResource
import kotlin.uuid.Uuid

/**
 * @param teamId the team to edit, null to create one
 * @param redirectToTeamlytics whether to go to the team's screen when leaving this one, rather than to the previous one
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditTeamScreen(teamId: Uuid?, redirectToTeamlytics: Boolean) {
    val viewModel = koinViewModel<EditTeamViewModel>()
    val navigator = LocalAppNavigator.current
    val exitScreen = {
        if (teamId != null && redirectToTeamlytics) {
            navigator.replace(AppRoute.Teamlytics(teamId))
        } else {
            navigator.pop()
        }
    }
    LaunchedEffect(Unit) {
        if (teamId != null) {
            viewModel.prepareEdition(teamId, onFailure = exitScreen)
        }
    }
    val isCompact = LocalIsCompact.current
    // the back and cancel buttons, and the system's and browser's back. Not leaving once saved, which has no changes
    // left to lose
    val onLeave = rememberDiscardChangesGuard(
        hasChanges = { viewModel.hasChanges },
        message = "This team has unsaved changes. Leave without saving them?",
        onLeave = exitScreen,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (teamId != null) "Edit Team" else "Create Team") },
                navigationIcon = {
                    BackIconButton(onClick = onLeave)
                }
            )
        }
    ) { scaffoldPadding ->
        val paddingValues = if (isCompact) PaddingValues(start = 16.dp, end = 16.dp)
        else PaddingValues(16.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .keyboardAwarePadding(scaffoldPadding)
                .padding(paddingValues)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TeamNameInput(viewModel)

            FormatNameInput(viewModel)

            ShowdownNamesInput(viewModel)

            PokepasteCard(
                viewModel,
                viewModel.format,
                title = "PokéPaste",
                emptyText = "Add your team's PokéPaste to see your Pokémon here",
                teamName = viewModel.teamName,
            )

            if (viewModel.canChooseSync) {
                SyncInput(viewModel)
            }

            Spacer(modifier = Modifier.weight(1f))

            HideKeyboardButton(Modifier.align(Alignment.End))
            ButtonBar(viewModel, teamId != null, onCancel = onLeave, exitScreen = exitScreen)
        }
    }

    if (viewModel.showNewSdNameDialog) {
        ShowdownNameDialog(viewModel)
    }
}

@Composable
private fun ButtonBar(
    viewModel: EditTeamViewModel,
    isEditing: Boolean,
    onCancel: () -> Unit,
    exitScreen: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.weight(1f)
        ) {
            Text("Cancel")
        }

        val snackBar = LocalSnackBar.current
        Button(
            onClick = {
                viewModel.saveTeam(
                    onSuccess = {
                        exitScreen()
                        snackBar.show(
                            if (isEditing) "Updated team successfully"
                            else "Created team successfully", SnackBar.Severity.SUCCESS
                        )
                    },
                    onError = { snackBar.show("Error: ${it.message}", SnackBar.Severity.ERROR) },
                )
            },
            modifier = Modifier.weight(1f),
            enabled = viewModel.isFormValid,
        ) {
            Text(
                if (isEditing) "Update Team" else "Create Team",
            )
        }
    }
}

@Composable
private fun TeamNameInput(viewModel: EditTeamViewModel) {
    Text(
        text = "Team Name",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )

    OutlinedTextField(
        value = viewModel.teamName,
        onValueChange = viewModel::updateTeamName,
        placeholder = { Text("Enter a name for your team") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        // not Next: the next field is the format's dropdown
        keyboardOptions = doneKeyboardOptions,
    )
}

@Composable
private fun FormatNameInput(viewModel: EditTeamViewModel) {
    Text(
        text = "Format",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )

    FormatSelector(
        format = viewModel.format,
        onFormatChange = { viewModel.format = it },
        modifier = Modifier.fillMaxWidth(),
        formats = viewModel.formats,
    )
}

@Composable
private fun SyncInput(viewModel: EditTeamViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "Sync with Google Drive",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (viewModel.syncWithCloud) "The team will be on all your devices"
                else "The team will stay on this device only. You can change it later from its menu",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Switch(checked = viewModel.syncWithCloud, onCheckedChange = { viewModel.syncWithCloud = it })
    }
}

@Composable
private fun ShowdownNamesInput(viewModel: EditTeamViewModel) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),

            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Showdown Names (${viewModel.sdNames.size})",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.width(16.dp))
            OutlinedIconButton(onClick = { viewModel.showAddNameDialog() }) {
                Icon(
                    painter = painterResource(Res.drawable.add),
                    contentDescription = "Add Name",
                    tint = MaterialTheme.colorScheme.defaultIconColor
                )
            }
        }

        if (viewModel.sdNames.isEmpty()) {
            Text(
                text = "No Showdown names added yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                viewModel.sdNames.forEach { name ->
                    FilterChip(
                        onClick = { viewModel.removeShowdownName(name) },
                        label = { Text(name) },
                        selected = false,
                        trailingIcon = {
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    )
                }
            }
        }
    }
}


@Composable
private fun ShowdownNameDialog(viewModel: EditTeamViewModel) {
    // the field owns its text and cursor: given back as a value, the iPad app on a Mac put the cursor back at the start
    // at each key in this dialog
    val nameState = rememberTextFieldState()
    val newName = nameState.text.toString()
    val isSdNameValid = isSdNameValid(newName)
    val addName = {
        viewModel.updateNewNameInput(newName)
        viewModel.addShowdownName()
    }
    AlertDialog(
        onDismissRequest = { viewModel.hideAddNameDialog() },
        title = { Text("Add Showdown Name") },
        text = {
            Column {
                OutlinedTextField(
                    state = nameState,
                    label = { Text("Name") },
                    placeholder = { Text("Enter your Showdown name") },
                    modifier = Modifier.fillMaxWidth(),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = doneKeyboardOptions,
                    onKeyboardAction = { performDefault -> if (isSdNameValid) addName() else performDefault() },
                    isError = !isSdNameValid && !newName.isEmpty(),
                    supportingText = {
                        when {
                            newName.contains('/') -> Text("Name cannot contain slash characters")
                            newName.length > 30 -> Text("Name must be 30 characters or less")
                            newName.isNotEmpty() && newName.isBlank() -> Text("Name cannot be empty")
                            else -> null
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = addName,
                enabled = isSdNameValid
            ) {
                Text(
                    "OK",
                    color = if (isSdNameValid) Color.Unspecified else Color.LightGray
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = { viewModel.hideAddNameDialog() }
            ) {
                Text("Cancel")
            }
        }
    )
}