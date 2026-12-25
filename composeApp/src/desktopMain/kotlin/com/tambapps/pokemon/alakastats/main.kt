package com.tambapps.pokemon.alakastats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.tambapps.pokemon.alakastats.ui.composables.LocalAppWindow
import com.tambapps.pokemon.alakastats.ui.theme.backgroundDark
import com.tambapps.pokemon.alakastats.ui.theme.backgroundLight
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import io.github.vinceglb.filekit.FileKit
import java.awt.Color
import java.awt.Dimension

fun main() {
    // the title bar's text is light in dark mode, as the other Mac apps': Java's windows are light ones otherwise.
    // Read when the first window is made
    System.setProperty("apple.awt.application.appearance", "system")
    FileKit.init(appId = "com.tambapps.pokemon.alakastats.desktop")
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Alakastats",
            // wide enough for the desktop layout (see ProvideIsCompact)
            state = rememberWindowState(
                position = WindowPosition(Alignment.Center),
                size = DpSize(1360.dp, 860.dp),
            ),
        ) {
            window.minimumSize = Dimension(400, 500)
            ThemedTitleBar()
            CompositionLocalProvider(LocalAppWindow provides window) {
                DesktopApp()
            }
        }
    }
}

/** Gives the title bar the color of the app's background: a transparent one shows the window's own background */
@Composable
private fun FrameWindowScope.ThemedTitleBar() {
    val background = if (isDarkThemeEnabled()) backgroundDark else backgroundLight
    LaunchedEffect(window, background) {
        window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
        window.background = Color(background.toArgb())
    }
}
