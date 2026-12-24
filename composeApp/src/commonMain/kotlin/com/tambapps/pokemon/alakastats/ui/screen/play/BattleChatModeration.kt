package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.ktor.http.encodeURLParameter

/** Where the messages of the battles' chat are reported, by e-mail, to be passed on to Showdown's moderators */
private const val REPORT_EMAIL = "tambapps@gmail.com"

/**
 * What can be done with a message of another player in the battle's chat: hiding their messages (as Showdown's
 * /ignore, kept between launches, undone from the lobby) or reporting it, by an e-mail ready to send
 * @param roomId the battle's room, told in the report
 */
@Composable
fun ChatMessageDialog(
    message: BattleChatMessage,
    roomId: String,
    onHide: () -> Unit,
    onDismiss: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(message.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (message.message.isNotEmpty()) Text("“${message.message}”")
                Text(
                    "Hiding their messages applies to all your battles; you can show them again from the Play screen.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onHide()
                onDismiss()
            }) { Text("Hide their messages") }
        },
        dismissButton = {
            TextButton(onClick = {
                uriHandler.openUri(reportUri(message, roomId))
                onDismiss()
            }) { Text("Report", color = MaterialTheme.colorScheme.error) }
        },
    )
}

private fun reportUri(message: BattleChatMessage, roomId: String): String {
    val subject = "Report of ${message.name} in a Showdown battle"
    val body = """
        |Player: ${message.name} (${message.userId})
        |Battle: https://play.pokemonshowdown.com/$roomId
        |Message: ${message.message}
        |
        |Why I report it:
        |""".trimMargin()
    return "mailto:$REPORT_EMAIL?subject=${subject.encodeURLParameter()}&body=${body.encodeURLParameter()}"
}
