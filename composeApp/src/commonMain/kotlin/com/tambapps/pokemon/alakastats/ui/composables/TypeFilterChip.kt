package com.tambapps.pokemon.alakastats.ui.composables

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.check
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.PokeType
import org.jetbrains.compose.resources.painterResource

// Material's opacity of what's disabled
private const val DISABLED_ALPHA = 0.38f

/**
 * A chip filtering by a type, picked from a menu of the types, by name, null for all of them
 *
 * @param enabledTypes the types which can be picked, the menu showing the others as disabled
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TypeFilterChip(
    type: PokeType?,
    onTypeChange: (PokeType?) -> Unit,
    modifier: Modifier = Modifier,
    enabledTypes: Collection<PokeType> = PokeType.entries,
) {
    var expanded by remember { mutableStateOf(false) }
    // the box anchors the menu under the chip
    Box(modifier) {
        FilterChip(
            selected = type != null,
            onClick = { expanded = true },
            label = { if (type != null) TypeBadge(type) else Text("Type", maxLines = 1) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("All types", fontWeight = if (type == null) FontWeight.Bold else null) },
                onClick = {
                    onTypeChange(null)
                    expanded = false
                },
            )
            HorizontalDivider()
            PokeType.entries.sortedBy { it.displayName }.forEach { entry ->
                val enabled = entry in enabledTypes
                DropdownMenuItem(
                    // the badge has its own colors: the disabled ones of the menu don't apply to it
                    text = { TypeBadge(entry, if (enabled) Modifier else Modifier.alpha(DISABLED_ALPHA)) },
                    enabled = enabled,
                    trailingIcon = if (entry == type) {
                        { Icon(painterResource(Res.drawable.check), contentDescription = "Selected", Modifier.size(18.dp)) }
                    } else null,
                    onClick = {
                        onTypeChange(entry)
                        expanded = false
                    },
                )
            }
        }
    }
}
