package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownStatus
import com.tambapps.pokemon.alakastats.ui.composables.LazyColumnWithScrollbar
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import org.koin.compose.viewmodel.koinViewModel

/**
 * Playing on Pokémon Showdown from the app. For now a spike of the connection: the login, then Showdown's protocol as
 * it comes, and a field to send it commands
 */
@Composable
fun PlayScreen() {
    val viewModel = koinViewModel<PlayViewModel>()
    val status by viewModel.status.collectAsState()
    val isCompact = LocalIsCompact.current
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(if (isCompact) Modifier.safeContentPadding().padding(horizontal = 8.dp) else Modifier.padding(24.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Play", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        ConnectionCard(viewModel, status, Modifier.widthIn(max = 600.dp).fillMaxWidth())
        ProtocolLog(viewModel, Modifier.fillMaxWidth().weight(1f))
        CommandField(viewModel, status is ShowdownStatus.Connected, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ConnectionCard(viewModel: PlayViewModel, status: ShowdownStatus, modifier: Modifier) {
    ElevatedCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (status) {
                ShowdownStatus.Disconnected -> {
                    Text("Not connected to Showdown")
                    Button(onClick = viewModel::connect) { Text("Connect") }
                }
                ShowdownStatus.Connecting -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp))
                    Text("Connecting to Showdown…", Modifier.padding(start = 12.dp))
                }
                is ShowdownStatus.Failed -> {
                    Text(status.message, color = MaterialTheme.colorScheme.error)
                    Button(onClick = viewModel::connect) { Text("Retry") }
                }
                is ShowdownStatus.Connected -> if (status.user.isNamed) {
                    Text("Logged in as ${status.user.name}", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = viewModel::disconnect) { Text("Disconnect") }
                } else LoginForm(viewModel, status.user.name)
            }
        }
    }
}

@Composable
private fun LoginForm(viewModel: PlayViewModel, guestName: String) {
    Text("Connected as $guestName. Log in with your Showdown account", style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = viewModel.name,
        onValueChange = { viewModel.name = it },
        label = { Text("Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = viewModel.password,
        onValueChange = { viewModel.password = it },
        label = { Text("Password") },
        supportingText = { Text("Leave it empty for a name without an account") },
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

@Composable
private fun ProtocolLog(viewModel: PlayViewModel, modifier: Modifier) {
    val listState = rememberLazyListState()
    val lines = viewModel.protocolLines
    // follows the protocol as it comes
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }
    LazyColumnWithScrollbar(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainer),
        state = listState,
    ) {
        items(lines) { line ->
            Text(
                line,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun CommandField(viewModel: PlayViewModel, isConnected: Boolean, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = viewModel.command,
            onValueChange = { viewModel.command = it },
            placeholder = { Text("/search gen9championsvgc2026regmd") },
            supportingText = { Text("To a room: battle-…|/choose move 1 1, move 2") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { viewModel.sendCommand() }),
            modifier = Modifier.weight(1f),
        )
        Button(onClick = viewModel::sendCommand, enabled = isConnected) { Text("Send") }
    }
}
