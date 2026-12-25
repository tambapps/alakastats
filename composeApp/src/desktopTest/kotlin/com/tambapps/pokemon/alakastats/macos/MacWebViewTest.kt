package com.tambapps.pokemon.alakastats.macos

import com.tambapps.pokemon.alakastats.ui.composables.HTML_BRIDGE_JS
import com.tambapps.pokemon.alakastats.ui.composables.IOS_BRIDGE_NAME
import java.awt.Toolkit
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals

class MacWebViewTest {

    // without a window: the page is loaded and run all the same
    @Test
    fun talksWithItsPage() {
        if (!isMacOs) return
        // no icon in the Dock. The toolkit starts macOS' main loop
        System.setProperty("apple.awt.UIElement", "true")
        Toolkit.getDefaultToolkit()

        val messages = LinkedBlockingQueue<String>()
        val webView = MacWebView(IOS_BRIDGE_NAME, messages::add)
        try {
            webView.loadHtml(
                """
                <html><body><script>
                $HTML_BRIDGE_JS
                function answer(text) { postToApp('answer: ' + text); }
                postToApp('loaded from ' + document.baseURI);
                </script></body></html>
                """,
                baseUrl = "https://example.com/",
            )
            assertEquals("loaded from https://example.com/", messages.poll(20, TimeUnit.SECONDS))
            webView.evaluate("answer('Pokémon 🦊')")
            assertEquals("answer: Pokémon 🦊", messages.poll(20, TimeUnit.SECONDS))
        } finally {
            webView.dispose()
        }
    }
}
