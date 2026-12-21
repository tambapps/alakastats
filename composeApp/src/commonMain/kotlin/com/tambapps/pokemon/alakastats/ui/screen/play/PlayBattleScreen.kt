package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownClient
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * A battle on Showdown. For now only says it started, with a button to forfeit it, for the opponent not to wait: the
 * field and the actions come next
 * @param roomId the battle's room
 */
@Composable
fun PlayBattleScreen(roomId: String) {
    val navigator = LocalAppNavigator.current
    val client = koinInject<ShowdownClient>()
    val search by client.search.collectAsState()
    val scope = rememberCoroutineScope()
    var isForfeiting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeContentPadding()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackIconButton(navigator)
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Battle started", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            search.games[roomId]?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            Text(roomId, style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = {
                    isForfeiting = true
                    scope.launch {
                        if (client.forfeit(roomId)) navigator.pop()
                        else error = "Not connected to Showdown"
                        isForfeiting = false
                    }
                },
                enabled = !isForfeiting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text("Forfeit")
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
