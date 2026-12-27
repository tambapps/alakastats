package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.help
import alakastats.composeapp.generated.resources.showdown
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Icon
import org.jetbrains.compose.resources.painterResource
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownSearch
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownStatus
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownUser
import com.tambapps.pokemon.alakastats.ui.composables.DropdownField
import com.tambapps.pokemon.alakastats.ui.composables.PokemonTeamPreview
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.InterceptLeave
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import org.koin.compose.viewmodel.koinViewModel
import kotlin.uuid.Uuid

/**
 * Playing on Pokémon Showdown from the app: the login to a Showdown account, kept between launches (not on the web,
 * see [ShowdownClient]), then the lobby,
 * looking for a match with one of the user's teams. A battle starting opens its screen. Leaving the lobby while
 * searching cancels the search first
 *
 * @param teamId the team to choose when the lobby opens, null for the last one chosen
 */
@Composable
fun PlayScreen(teamId: Uuid?) {
    val viewModel = koinViewModel<PlayViewModel>()
    val navigator = LocalAppNavigator.current
    LaunchedEffect(teamId) { viewModel.open(teamId) }
    LaunchedEffect(viewModel) {
        viewModel.battleStarts.collect { navigator.push(AppRoute.PlayBattle(it)) }
    }
    if (viewModel.mustCancelToLeave) InterceptLeave(viewModel::leaveLobby)
    val status by viewModel.status.collectAsState()
    val isRestoringSession by viewModel.isRestoringSession.collectAsState()
    val isCompact = LocalIsCompact.current
    var showHelp by remember { mutableStateOf(false) }
    if (showHelp) PlayHelpDialog(onDismiss = { showHelp = false })
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .then(if (isCompact) Modifier.safeContentPadding().padding(horizontal = 8.dp) else Modifier.padding(24.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            // Showdown's icon: it's on Showdown that the user plays
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(Res.drawable.showdown),
                    contentDescription = "Pokémon Showdown",
                    modifier = Modifier.size(36.dp).padding(end = 8.dp),
                )
                Text("Play", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            // at the top right, apart from the title: how it works, above all hiding or reporting a player of the
            // chat, which the battle's screen doesn't tell
            IconButton(onClick = { showHelp = true }, modifier = Modifier.align(Alignment.CenterEnd)) {
                Icon(painterResource(Res.drawable.help), contentDescription = "Help", modifier = Modifier.size(24.dp))
            }
        }
        val contentModifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
        val user = (status as? ShowdownStatus.Connected)?.user
        when {
            user != null && user.isNamed -> Lobby(viewModel, user, contentModifier)
            status is ShowdownStatus.Connecting -> Waiting(
                if ((status as ShowdownStatus.Connecting).isReconnection) "Reconnecting to Showdown…" else "Connecting to Showdown…",
                contentModifier,
            )
            isRestoringSession -> Waiting("Logging in to Showdown…", contentModifier)
            status is ShowdownStatus.Failed -> ConnectionFailed((status as ShowdownStatus.Failed).message, viewModel, contentModifier)
            status is ShowdownStatus.Disconnected -> ConnectionFailed("Not connected to Showdown", viewModel, contentModifier)
            else -> LoginCard(viewModel, contentModifier)
        }
    }
    viewModel.popup?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissPopup,
            title = { Text("Showdown") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = viewModel::dismissPopup) { Text("OK") } },
        )
    }
}

@Composable
internal fun Waiting(text: String, modifier: Modifier, showsProgress: Boolean = true) {
    Row(modifier.padding(vertical = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        // nothing moving in a battle, where it would distract
        if (showsProgress) CircularProgressIndicator(Modifier.size(24.dp))
        Text(text, Modifier.padding(start = if (showsProgress) 12.dp else 0.dp))
    }
}

@Composable
private fun ConnectionFailed(message: String, viewModel: PlayViewModel, modifier: Modifier) {
    ElevatedCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, color = MaterialTheme.colorScheme.error)
            Button(onClick = viewModel::connect) { Text("Retry") }
        }
    }
}

@Composable
private fun LoginCard(viewModel: PlayViewModel, modifier: Modifier) {
    ElevatedCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Log in with your Showdown account", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                if (viewModel.isSessionKept) "You stay logged in on this device. Your password isn't kept."
                else "You stay logged in until the page is reloaded. Your password is never saved, only kept in memory until " +
                    "then to log in again if the connection drops.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = viewModel.name,
                onValueChange = { viewModel.name = it },
                label = { Text("Showdown name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = viewModel.password,
                onValueChange = { viewModel.password = it },
                label = { Text("Password") },
                supportingText = { Text("Leave it empty for a name without an account, not kept") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { viewModel.login() }),
                modifier = Modifier.fillMaxWidth(),
            )
            viewModel.loginError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = viewModel::login, enabled = !viewModel.isLoggingIn) {
                Text(if (viewModel.isLoggingIn) "Logging in…" else "Log in")
            }
        }
    }
}

@Composable
private fun Lobby(viewModel: PlayViewModel, user: ShowdownUser, modifier: Modifier) {
    val search by viewModel.search.collectAsState()
    val battleRooms by viewModel.battleRooms.collectAsState()
    // read again once a battle is left, its result counted
    LaunchedEffect(user.name, battleRooms.size) { viewModel.loadRatings(user.name) }
    AccountCard(viewModel, user, modifier)
    if (battleRooms.isNotEmpty()) BattlesInProgress(battleRooms, search, modifier)
    TeamCard(viewModel, modifier)
    SearchCard(viewModel, search, modifier)
    if (viewModel.hiddenChatUsers.isNotEmpty()) HiddenChatUsersCard(viewModel, modifier)
}

/** The players whose messages the battles' chat hides (from a message clicked in a battle), to show them again */
@Composable
private fun HiddenChatUsersCard(viewModel: PlayViewModel, modifier: Modifier) {
    ElevatedCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Hidden from the chat", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            for (name in viewModel.hiddenChatUsers) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f))
                    OutlinedButton(onClick = { viewModel.showChatFrom(name) }) { Text("Show") }
                }
            }
        }
    }
}

@Composable
private fun AccountCard(viewModel: PlayViewModel, user: ShowdownUser, modifier: Modifier) {
    ElevatedCard(modifier) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Logged in as", style = MaterialTheme.typography.bodySmall)
                // to copy it, e.g. to send to a friend who challenges it
                SelectionContainer {
                    Text(user.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            OutlinedButton(onClick = viewModel::logout) { Text("Log out") }
        }
    }
}

@Composable
private fun BattlesInProgress(battleRooms: List<String>, search: ShowdownSearch, modifier: Modifier) {
    val navigator = LocalAppNavigator.current
    ElevatedCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Battles in progress", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            for (roomId in battleRooms) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(search.games[roomId] ?: roomId, Modifier.weight(1f))
                    Button(onClick = { navigator.leaveScreen { navigator.push(AppRoute.PlayBattle(roomId)) } }) { Text("Open") }
                }
            }
        }
    }
}

@Composable
private fun TeamCard(viewModel: PlayViewModel, modifier: Modifier) {
    ElevatedCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val teams = viewModel.teams
            when {
                viewModel.isLoadingTeams -> Waiting("Loading your teams…", Modifier.fillMaxWidth())
                teams.isEmpty() -> Text("No team to play with: create one in Teams")
                else -> {
                    DropdownField(
                        label = "Team",
                        selected = teams.find { it.id == viewModel.selectedTeamId } ?: teams.first(),
                        options = teams,
                        optionText = { it.name },
                        onSelect = viewModel::selectTeam,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val team = viewModel.selectedTeam
                    if (viewModel.isLoadingTeam) {
                        Waiting("Loading the team…", Modifier.fillMaxWidth())
                    } else if (team != null) {
                        PokemonTeamPreview(team.pokePaste, fillWidth = true, modifier = Modifier.fillMaxWidth())
                        FormatLine(team.format, viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatLine(format: Format, viewModel: PlayViewModel) {
    if (format.showdownId == null) {
        Text(
            "This team's format (${format.displayedName}) isn't played on Showdown. Change it by editing the team.",
            color = MaterialTheme.colorScheme.error,
        )
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Format", style = MaterialTheme.typography.bodySmall)
            Text(format.displayedName, fontWeight = FontWeight.Bold)
            // nothing while the ratings are being read
            if (viewModel.ratings != null) {
                val rating = viewModel.rating
                Text(
                    if (rating == null) "Not ranked yet in this format"
                    else buildString {
                        append("Elo ${rating.elo}")
                        rating.gxe?.let { append(" · GXE $it%") }
                        append(" · ${rating.wins}W ${rating.losses}L")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Text("Best of 3", Modifier.padding(end = 8.dp))
        Switch(checked = viewModel.bestOf3, onCheckedChange = viewModel::changeBestOf3)
    }
}

@Composable
private fun SearchOption(
    text: String,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isEnabled: Boolean,
    modifier: Modifier,
) {
    Row(
        modifier.toggleable(isChecked, enabled = isEnabled, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = isChecked, onCheckedChange = null, enabled = isEnabled)
        Text(text, Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun SearchCard(viewModel: PlayViewModel, search: ShowdownSearch, modifier: Modifier) {
    if (viewModel.isLeavingLobby) {
        ElevatedCard(modifier) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Text("Cancelling the search…", Modifier.padding(start = 12.dp), fontWeight = FontWeight.Bold)
            }
        }
    } else if (search.isSearching) {
        ElevatedCard(modifier) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Text("Searching…", Modifier.padding(start = 12.dp).weight(1f), fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = viewModel::cancelSearch) { Text("Cancel") }
            }
        }
    } else {
        val isStarting = viewModel.isStartingSearch
        // as Showdown's /allowbots and /hidereplay, kept for the next searches
        SearchOption("Allow matches against bots", viewModel.allowBots, viewModel::changeAllowBots, !isStarting, modifier)
        SearchOption("Private replays", viewModel.privateReplays, viewModel::changePrivateReplays, !isStarting, modifier)
        Button(
            onClick = viewModel::searchMatch,
            enabled = !isStarting && viewModel.selectedTeam != null && !viewModel.isLoadingTeam && viewModel.formatId != null,
            modifier = modifier,
        ) {
            // Showdown checks the team before searching: it can take a few seconds
            if (isStarting) {
                CircularProgressIndicator(
                    Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current,
                )
                Text("Starting the search…", Modifier.padding(start = 8.dp))
            } else {
                Text("Search for a match")
            }
        }
    }
}
