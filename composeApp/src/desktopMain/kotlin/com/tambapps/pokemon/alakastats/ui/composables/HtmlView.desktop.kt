package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** No web view yet (see [canShowHtml]): what needs one is hidden, this is only for what would be missed */
@Composable
actual fun HtmlView(html: String, baseUrl: String, bridge: HtmlBridge, modifier: Modifier, obscured: Boolean) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Text("Not available in the desktop app yet")
    }
}
