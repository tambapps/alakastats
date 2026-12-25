package com.tambapps.pokemon.alakastats.macos

import com.sun.jna.Callback
import com.sun.jna.Pointer
import java.util.concurrent.ConcurrentHashMap
import javax.swing.SwingUtilities

/**
 * macOS' own web view (WKWebView, the one of the iOS app), laid over the content of a window.
 *
 * Its functions can be called from any thread: they do their work later, in order, in macOS' main thread
 *
 * @param messageHandlerName the page posts to the app with window.webkit.messageHandlers.<name>.postMessage(string)
 * @param onMessage called in Swing's thread
 */
internal class MacWebView(private val messageHandlerName: String, private val onMessage: (String) -> Unit) {

    // only used in macOS' main thread
    private lateinit var view: Pointer
    private lateinit var handler: Pointer

    init {
        ObjC.onMainThread {
            ObjC.loadFramework("WebKit")
            val configuration = ObjC.new("WKWebViewConfiguration")
            handler = checkNotNull(ObjC.send(messageHandlerClass, "new"))
            listeners[Pointer.nativeValue(handler)] = onMessage
            ObjC.send(
                checkNotNull(ObjC.send(configuration, "userContentController")),
                "addScriptMessageHandler:name:", handler, ObjC.string(messageHandlerName)
            )
            view = checkNotNull(
                ObjC.send(
                    checkNotNull(ObjC.send(ObjC.classOf("WKWebView"), "alloc")),
                    "initWithFrame:configuration:", CGRect(), configuration
                )
            )
            ObjC.release(configuration)
            // no white flash before the page is there
            ObjC.send(
                view, "setValue:forKey:",
                ObjC.send(ObjC.classOf("NSNumber"), "numberWithBool:", ObjC.bool(false)), ObjC.string("drawsBackground")
            )
            // stays at the same distance from the window's top when it's resized, until setBounds is called again
            ObjC.send(view, "setAutoresizingMask:", NS_VIEW_MIN_Y_MARGIN)
        }
    }

    /** @param windowHandle the NSWindow */
    fun attachTo(windowHandle: Long) = ObjC.onMainThread {
        ObjC.send(checkNotNull(ObjC.send(Pointer(windowHandle), "contentView")), "addSubview:", view)
    }

    /**
     * In points, from the top left of the window's content
     * @param contentHeight the height of the window's content, macOS counting from its bottom
     */
    fun setBounds(x: Double, y: Double, width: Double, height: Double, contentHeight: Double) = ObjC.onMainThread {
        ObjC.send(view, "setFrame:", CGRect(x, contentHeight - y - height, width, height))
    }

    fun setHidden(hidden: Boolean) = ObjC.onMainThread {
        ObjC.send(view, "setHidden:", ObjC.bool(hidden))
        if (hidden) giveKeyboardBack()
    }

    fun loadHtml(html: String, baseUrl: String) = ObjC.onMainThread {
        val url = ObjC.send(ObjC.classOf("NSURL"), "URLWithString:", ObjC.string(baseUrl))
        ObjC.send(view, "loadHTMLString:baseURL:", ObjC.string(html), url)
    }

    fun evaluate(script: String) = ObjC.onMainThread {
        ObjC.send(view, "evaluateJavaScript:completionHandler:", ObjC.string(script), null)
    }

    /** Nothing must be called after it */
    fun dispose() = ObjC.onMainThread {
        listeners.remove(Pointer.nativeValue(handler))
        // the content controller keeps its handlers
        ObjC.send(
            checkNotNull(ObjC.send(checkNotNull(ObjC.send(view, "configuration")), "userContentController")),
            "removeScriptMessageHandlerForName:", ObjC.string(messageHandlerName)
        )
        giveKeyboardBack()
        ObjC.send(view, "removeFromSuperview")
        ObjC.release(view)
        ObjC.release(handler)
    }

    // once clicked, the page has the keyboard: gone or hidden, nothing would get it until the next click in the app
    private fun giveKeyboardBack() {
        // null once the window is closed
        val nsWindow = ObjC.send(view, "window") ?: return
        ObjC.send(nsWindow, "makeFirstResponder:", ObjC.send(nsWindow, "contentView"))
    }

    private companion object {
        const val NS_VIEW_MIN_Y_MARGIN = 8L

        // by the address of their handler
        val listeners = ConcurrentHashMap<Long, (String) -> Unit>()

        // kept here for the JVM not to collect it, see ObjC
        val didReceiveMessage = object : Callback {
            @Suppress("unused") // called by JNA
            fun callback(self: Pointer, selector: Pointer, contentController: Pointer, message: Pointer) {
                val listener = listeners[Pointer.nativeValue(self)] ?: return
                val text = ObjC.send(message, "body")?.let(ObjC::stringValue) ?: return
                SwingUtilities.invokeLater { listener(text) }
            }
        }

        // an Objective-C class can only be defined once
        val messageHandlerClass: Pointer by lazy {
            ObjC.defineClass(
                name = "AlakastatsScriptMessageHandler",
                method = "userContentController:didReceiveScriptMessage:",
                types = "v@:@@",
                implementation = didReceiveMessage,
            )
        }
    }
}
