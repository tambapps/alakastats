package com.tambapps.pokemon.alakastats.ui.screen.play

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.send
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.ui.composables.HideKeyboardButton
import org.jetbrains.compose.resources.painterResource

/**
 * Writing in the battle's chat, under its log, which shows the messages sent: Enter or the button sends, also once
 * the battle ended (gg)
 */
@Composable
fun BattleChat(viewModel: PlayBattleViewModel, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // sending keeps the keyboard, and the log above is a web view, whose touches may not reach the app to close it
        HideKeyboardButton(Modifier.padding(end = 8.dp))
        OutlinedTextField(
            value = viewModel.chatMessage,
            onValueChange = { viewModel.chatMessage = it },
            placeholder = { Text("Message") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { viewModel.sendChat() }),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = viewModel::sendChat, enabled = viewModel.chatMessage.isNotBlank()) {
            Icon(painterResource(Res.drawable.send), contentDescription = "Send", modifier = Modifier.size(24.dp))
        }
    }
}
