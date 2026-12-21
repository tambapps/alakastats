package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.overview

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.more_vert
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.PlatformType
import com.tambapps.pokemon.alakastats.platform
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.PokemonData
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.computeWinRatePercentage
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.composables.HideKeyboardButton
import com.tambapps.pokemon.alakastats.ui.composables.PokepastePokemon
import com.tambapps.pokemon.alakastats.ui.composables.bottomAboveKeyboard
import com.tambapps.pokemon.alakastats.ui.composables.hideKeyboardOnTap
import com.tambapps.pokemon.alakastats.ui.composables.ScrollToTopIfNeeded
import com.tambapps.pokemon.alakastats.ui.screen.home.buttonTextStyle
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.NbReplaysText
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.WinRateText
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.rememberGuardedChange
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.defaultIconColor
import org.jetbrains.compose.resources.painterResource

@Composable
fun OverviewTab(viewModel: OverviewViewModel) {
    val isCompact = LocalIsCompact.current
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize().then(if (viewModel.isEditingNotes) Modifier.hideKeyboardOnTap() else Modifier)) {
        if (isCompact) {
            OverviewTabMobile(viewModel, scrollState)
        } else {
            OverviewTabDesktop(viewModel, scrollState)
        }
        if (viewModel.isEditingNotes) {
            // the notes are multiline, and the Save / Cancel buttons are at the top, maybe scrolled away
            // the tab bar is below the tab: imePadding would leave its height between the button and the keyboard
            Box(Modifier.matchParentSize().bottomAboveKeyboard()) {
                HideKeyboardButton(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp), floating = true)
            }
        }
    }
    ScrollToTopIfNeeded(viewModel, scrollState)
}

@Composable
internal fun FormatText(format: Format, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = format.displayedName,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold
    )
}

@Composable
internal fun TeamName(team: Teamlytics, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = team.name,
        style = MaterialTheme.typography.displayLarge,
        fontWeight = FontWeight.Bold
    )
}

@Composable
internal fun Header(team: Teamlytics) {
    if (team.replays.isEmpty()) {
        NbReplaysText(
            team = team,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        return
    }
    Row(
        modifier = Modifier.padding(vertical = 8.dp)
    ) {
        Spacer(Modifier.weight(1f))
        NbReplaysText(team)
        Spacer(Modifier.width(32.dp))
        val winRate = team.computeWinRatePercentage()
        WinRateText(winRate)
        Spacer(Modifier.weight(1f))
    }
}

@Composable
internal fun PokePasteTitle() {
    Text(
        text = "PokePaste",
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold
    )
}

@Composable
internal fun NoteEditingButtons(viewModel: OverviewViewModel) {
    val snackBar = LocalSnackBar.current
    Button(
        onClick = { viewModel.saveNotes(snackBar) }
    ) {
        Text("Save Notes", style = buttonTextStyle)
    }
    Spacer(Modifier.width(8.dp))
    OutlinedButton(onClick = { viewModel.cancelEditingNotes() }) {
        Text("Cancel")
    }
}

@Composable
internal fun MoreActionsButton(viewModel: OverviewViewModel) {
    var isMenuExpanded by remember { mutableStateOf(false) }


    OutlinedIconButton(
        onClick = { isMenuExpanded = !isMenuExpanded },
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.defaultIconColor)
    ) {
        Icon(
            modifier = Modifier.size(40.dp),
            painter = painterResource(Res.drawable.more_vert),
            contentDescription = "More",
            tint = MaterialTheme.colorScheme.defaultIconColor
        )
        DropdownMenu(
            expanded = isMenuExpanded,
            onDismissRequest = { isMenuExpanded = false }
        ) {
            val snackBar = LocalSnackBar.current
            DropdownMenuItem(
                text = { Text("Export") },
                onClick = {
                    isMenuExpanded = false
                    viewModel.exportTeam(snackBar)
                }
            )
            // a viewer of a shared team can only export it
            if (viewModel.isReadOnly) return@DropdownMenu
            val navigator = LocalAppNavigator.current
            val guardedChange = rememberGuardedChange()
            // on Showdown, only in the apps (not on the web), for a format it has
            if (platform.type != PlatformType.Web && viewModel.team.format.showdownId != null) {
                DropdownMenuItem(
                    text = { Text("Play with this team") },
                    onClick = {
                        isMenuExpanded = false
                        guardedChange { navigator.navigateToTopLevel(AppRoute.Play(viewModel.team.id)) }
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Edit team") },
                onClick = {
                    isMenuExpanded = false
                    guardedChange {
                        // don't push because when coming to the screen, this screen doesn't recompose and take into account the updated team
                        navigator.replace(AppRoute.EditTeam(viewModel.team.id, redirectToTeamlytics = true))
                    }
                }
            )

            val alreadyHasNotes = viewModel.team.notes != null
            DropdownMenuItem(
                text = {
                    Text(
                        if (!alreadyHasNotes) "Add notes" else "Edit notes"
                    )
                },
                onClick = {
                    guardedChange { viewModel.editNotes() }
                    isMenuExpanded = false
                }
            )

            if (alreadyHasNotes) {
                DropdownMenuItem(
                    text = { Text("Remove notes") },
                    onClick = {
                        guardedChange { viewModel.removeNotes() }
                        isMenuExpanded = false
                    }
                )
            }

        }
    }
}

@Composable
internal fun NotedPokepastePokemon(
    viewModel: OverviewViewModel,
    pokemon: Pokemon,
    modifier: Modifier = Modifier,
) {
    val team = viewModel.team
    val notes = viewModel.pokemonNotes[pokemon.name]
    if (viewModel.isEditingNotes) {
        PokepastePokemon(
            team = team,
            pokemon = pokemon,
            pokemonData = team.data.pokemonData[pokemon.name.normalized],
            modifier = modifier,
            onNotesChanged = { viewModel.pokemonNotes[pokemon.name] = it },
            notes = notes
        )
    } else {
        val navigator = LocalAppNavigator.current
        PokepastePokemon(
            format = team.format,
            isOts = team.pokePaste.isOts,
            pokemon = pokemon,
            pokemonData = team.data.pokemonData[pokemon.name.normalized],
            modifier = modifier,
            notes = notes,
            onClick = {
                navigator.push(AppRoute.PokemonDetails(team.id, pokemon.name.normalized.value))
            }
        )
    }
}


@Composable
fun PokepastePokemon(
    team: Teamlytics,
    pokemon: Pokemon,
    pokemonData: PokemonData?,
    modifier: Modifier = Modifier,
    onNotesChanged: (String) -> Unit,
    notes: String? = null,
) = PokepastePokemon(
    format = team.format,
    isOts = team.pokePaste.isOts,
    pokemon = pokemon,
    pokemonData = pokemonData,
    modifier = modifier,
    notes = notes,
    onClick = null
) {
    OutlinedTextField(
        notes ?: "",
        onValueChange = onNotesChanged,
        placeholder = { Text("Tap notes") },
        textStyle = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(bottom = 16.dp)
    )
}

private val noteTextFieldTextStyle
    @Composable
    get() = MaterialTheme.typography.bodyLarge

@Composable
internal fun NoteTextOrTextField(
    viewModel: OverviewViewModel,
    notes: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
) {
    if (viewModel.isEditingNotes) {
        OutlinedTextField(
            value = notes,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            modifier = Modifier.fillMaxWidth(),
            textStyle = noteTextFieldTextStyle
        )
    } else if (notes.isNotBlank()) {
        Text(notes, style = noteTextFieldTextStyle)
    }
}

