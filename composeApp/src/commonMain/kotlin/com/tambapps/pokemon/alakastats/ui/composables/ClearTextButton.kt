package com.tambapps.pokemon.alakastats.ui.composables

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.cancel
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource

/**
 * Trailing icon of a text field clearing its text: a gray circle with a cross cut out of it, like on iOS. It can't take
 * the focus: the text field keeps it (and the keyboard stays open) to type the new value
 */
@Composable
fun ClearTextButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.focusProperties { canFocus = false }) {
        Icon(
            painterResource(Res.drawable.cancel),
            contentDescription = "Clear",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp),
        )
    }
}
