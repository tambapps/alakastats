package com.tambapps.pokemon.alakastats.util

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import java.awt.datatransfer.StringSelection

@OptIn(ExperimentalComposeUiApi::class)
actual suspend fun copyToClipboard(clipboard: Clipboard, label: String, text: String): Boolean {
    clipboard.setClipEntry(ClipEntry(StringSelection(text)))
    return true
}
