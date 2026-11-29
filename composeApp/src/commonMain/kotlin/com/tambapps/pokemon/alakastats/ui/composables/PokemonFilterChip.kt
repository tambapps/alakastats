package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite

/**
 * A Pokémon in a list of Pokémon to pick, marked when it leads.
 *
 * @param onToggleLead when given, a "Lead" checkbox shows whether the Pokémon leads, a click on the chip toggling it
 * (the chip's [onClick] is then not called). Disabled with [canToggleLead] false, e.g. when 2 Pokémon already lead
 * @param onRemove when given, the "×" is a button removing the Pokémon. Otherwise it only decorates the chip
 */
@Composable
fun PokemonFilterChip(
    pokemonName: PokemonName,
    onClick: () -> Unit,
    asLead: Boolean,
    selected: Boolean = asLead,
    modifier: Modifier = Modifier,
    onToggleLead: (() -> Unit)? = null,
    canToggleLead: Boolean = true,
    onRemove: (() -> Unit)? = null,
    ) {
    val height = 70.dp

    FilterChip(
        modifier = modifier.height(height).padding(vertical = 4.dp),
        onClick = when {
            onToggleLead == null -> onClick
            canToggleLead -> onToggleLead
            else -> ({})
        },
        leadingIcon = {
            PokemonSprite(
                pokemonName,
                modifier = Modifier.size(height).padding(bottom = 8.dp),
                facingDirection = FacingDirection.RIGHT
            )
        },
        label = {
            if (onToggleLead == null) {
                Text(
                    text = pokemonName.pretty + (if (asLead) "\nas lead" else ""),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineSmall
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = pokemonName.pretty,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // no onCheckedChange: the whole chip is the touch target
                        Checkbox(checked = asLead, onCheckedChange = null, enabled = canToggleLead)
                        Text("Lead", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        selected = selected,
        trailingIcon = {
            if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.semantics { contentDescription = "Remove ${pokemonName.pretty}" }
                ) {
                    Text(text = "×", style = MaterialTheme.typography.headlineSmall)
                }
            } else {
                Text(
                    text = "×",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    )
}
