package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import com.tambapps.pokemon.alakastats.macos.MacWebView
import com.tambapps.pokemon.alakastats.macos.isMacOs

/** The app's window, null without one (in tests) */
val LocalAppWindow = staticCompositionLocalOf<ComposeWindow?> { null }

/**
 * As on the web, the page is laid over the canvas Compose draws everything on, where this composable is: anything
 * Compose would draw on top of it (a dialog, a menu) ends up below it
 */
@Composable
actual fun HtmlView(html: String, baseUrl: String, bridge: HtmlBridge, modifier: Modifier, obscured: Boolean) {
    val window = LocalAppWindow.current
    if (window == null || !isMacOs) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("Only available on macOS") }
        return
    }
    val density = LocalDensity.current
    // the page's side of the bridge is the iOS app's, the web view being the same
    val webView = remember(window, bridge) { MacWebView(IOS_BRIDGE_NAME, bridge.onMessage) }
    DisposableEffect(webView) {
        webView.attachTo(window.windowHandle)
        bridge.evaluator = webView::evaluate
        onDispose {
            bridge.evaluator = null
            webView.dispose()
        }
    }
    LaunchedEffect(webView, html) { webView.loadHtml(html, baseUrl) }
    LaunchedEffect(webView, obscured) { webView.setHidden(obscured) }
    Box(
        modifier.onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            // from pixels to macOS' points
            with(density) {
                webView.setBounds(
                    x = bounds.left.toDp().value.toDouble(),
                    y = bounds.top.toDp().value.toDouble(),
                    width = bounds.width.toDp().value.toDouble(),
                    height = bounds.height.toDp().value.toDouble(),
                    contentHeight = window.contentPane.height.toDouble(),
                )
            }
        }
    )
}
