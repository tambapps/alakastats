package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * How playing on Showdown from the app works, from the lobby's help button: above all how to hide or report a player
 * of the chat, which nothing on the battle's screen tells (a message is clicked)
 */
@Composable
fun PlayHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Playing on Showdown") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HelpSection(
                    "Battles",
                    "Log in with your Pokémon Showdown account, pick a team and search for a match on Showdown's ladder. " +
                        "At the end of each game, its replay is saved on Showdown and added to the team you played with.",
                )
                HelpSection(
                    "Chat",
                    "The battle's chat is in its log, where you can write to your opponent. On a phone, open the log " +
                        "with its button at the top: a dot on it means a new message came.",
                )
                HelpSection(
                    "Hiding a player",
                    "Tap a player's message in the log, then Hide their messages: you won't see their messages " +
                        "anymore, in any of your battles. The players you hid are listed on this screen, where you can " +
                        "show their messages again.",
                )
                HelpSection(
                    "Reporting a message",
                    "Tap the message in the log, then Report: an e-mail is written for you to the app's developer, " +
                        "with the player, the battle and the message, to which you add why you report it. Reports are " +
                        "passed on to Showdown's moderators, as Showdown's rules apply in its battles.",
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}

@Composable
private fun HelpSection(title: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
