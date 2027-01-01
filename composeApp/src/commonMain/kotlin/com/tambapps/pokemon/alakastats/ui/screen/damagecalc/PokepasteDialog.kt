package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.pokepaste.parser.PokePasteParseException
import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import org.koin.compose.koinInject

private const val MIN_LINES = 8
private const val MAX_LINES = 12

/**
 * Dialog to paste the set of a pokemon, the first one of the pokepaste when it has several
 */
@Composable
internal fun PokepasteDialog(title: String, onPokemonPasted: (Pokemon) -> Unit, onDismissRequest: () -> Unit) {
    val parser = koinInject<PokepasteParser>()
    var text by remember { mutableStateOf("") }
    var error: String? by remember { mutableStateOf(null) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    error = null
                },
                label = { Text("PokéPaste") },
                placeholder = { Text("The set of the Pokémon") },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                minLines = MIN_LINES,
                maxLines = MAX_LINES,
                isError = error != null,
                supportingText = error?.let { ({ Text(it) }) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    try {
                        val pokemon = parser.parse(text).pokemons.firstOrNull()
                        if (pokemon == null) {
                            error = "No Pokémon in this pokepaste"
                        } else {
                            onPokemonPasted(pokemon)
                            onDismissRequest()
                        }
                    } catch (e: PokePasteParseException) {
                        error = "Invalid pokepaste: ${e.message}"
                    }
                },
                enabled = text.isNotBlank(),
            ) {
                Text("Fill")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        },
    )
}
