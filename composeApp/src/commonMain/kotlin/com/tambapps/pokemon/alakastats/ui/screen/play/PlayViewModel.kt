package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownClient
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownStatus
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The Play screen, for now a spike: connects to Showdown, logs in, and shows the protocol as it comes
 */
class PlayViewModel(private val client: ShowdownClient) : ViewModel() {

    val status: StateFlow<ShowdownStatus> = client.status

    /** The protocol's lines received since the screen was opened, the last ones only */
    val protocolLines = mutableStateListOf<String>()

    var name by mutableStateOf("")
    var password by mutableStateOf("")
    var command by mutableStateOf("")

    var isLoggingIn by mutableStateOf(false)
        private set
    var loginError by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            client.messages.collect { message ->
                val room = message.roomId.ifEmpty { "global" }
                protocolLines.addAll(message.lines.map { "[$room] $it" })
                if (protocolLines.size > MAX_LINES) protocolLines.removeRange(0, protocolLines.size - MAX_LINES)
            }
        }
        client.connect()
    }

    fun connect() = client.connect()

    fun disconnect() = client.disconnect()

    fun login() {
        if (isLoggingIn) return
        isLoggingIn = true
        loginError = null
        viewModelScope.launch {
            client.login(name.trim(), password)
                .onLeft { loginError = it }
                .onRight { password = "" }
            isLoggingIn = false
        }
    }

    /**
     * Sends the command typed: to the global room, or to the room before a `|`, e.g. `battle-gen9vgc-123|/choose move 1`
     */
    fun sendCommand() {
        val text = command.trim()
        if (text.isEmpty()) return
        val roomId = if ('|' in text) text.substringBefore('|') else ""
        val message = if ('|' in text) text.substringAfter('|') else text
        viewModelScope.launch {
            if (client.send(roomId, message)) {
                protocolLines.add("> ${roomId.ifEmpty { "global" }}|$message")
                command = ""
            } else loginError = "Not connected to Showdown"
        }
    }

    private companion object {
        const val MAX_LINES = 1000
    }
}
