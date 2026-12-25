package com.tambapps.pokemon.alakastats.macos

import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.util.concurrent.ConcurrentLinkedQueue

internal val isMacOs = System.getProperty("os.name").startsWith("Mac")

/** Calls to macOS' Objective-C frameworks, from the JVM. AppKit and WebKit only take them in [onMainThread] */
internal object ObjC {

    private val runtime = NativeLibrary.getInstance("objc")
    private val system = NativeLibrary.getInstance("System")
    private val msgSend = runtime.getFunction("objc_msgSend")
    private val mainQueue = system.getGlobalVariableAddress("_dispatch_main_q")

    private val tasks = ConcurrentLinkedQueue<() -> Unit>()

    // kept here: a callback collected by the JVM's garbage collector would crash the app when called.
    // The main queue runs its tasks in order, so each call runs the oldest one
    private val runNextTask = object : Callback {
        @Suppress("unused") // called by JNA
        fun callback(context: Pointer?) {
            runCatching { tasks.poll()?.invoke() }.onFailure { it.printStackTrace() }
        }
    }

    /** Loads a framework, for its classes to be found by [classOf] and its functions to be called */
    fun loadFramework(name: String): NativeLibrary =
        NativeLibrary.getInstance("/System/Library/Frameworks/$name.framework/$name")

    /** Frees the temporary objects (e.g. a [string]) made by the block at its end. Not needed in [onMainThread] */
    inline fun <T> autoreleasePool(block: () -> T): T {
        val pool = pushPool()
        try {
            return block()
        } finally {
            popPool(pool)
        }
    }

    fun pushPool(): Pointer = function("objc_autoreleasePoolPush").invokePointer(emptyArray())

    fun popPool(pool: Pointer) = function("objc_autoreleasePoolPop").invokeVoid(arrayOf(pool))

    /**
     * Runs it later in macOS' main thread, which isn't Swing's. Never waits for it: the main thread may itself be
     * waiting for Swing's
     */
    fun onMainThread(task: () -> Unit) {
        tasks.add(task)
        system.getFunction("dispatch_async_f").invokeVoid(arrayOf(mainQueue, null, runNextTask))
    }

    fun classOf(name: String): Pointer =
        checkNotNull(function("objc_getClass").invokePointer(arrayOf(name))) { "No $name class" }

    fun selector(name: String): Pointer = function("sel_registerName").invokePointer(arrayOf(name))

    /** Sends a message returning an object, or nothing */
    fun send(receiver: Pointer, selector: String, vararg args: Any?): Pointer? =
        msgSend.invokePointer(arrayOf(receiver, selector(selector), *args))

    /** Sends a message returning a BOOL */
    fun sendForBoolean(receiver: Pointer, selector: String, vararg args: Any?): Boolean =
        msgSend.invokeInt(arrayOf(receiver, selector(selector), *args)) and 0xFF != 0

    /** Makes an object, to release once done with it */
    fun new(className: String): Pointer = checkNotNull(send(classOf(className), "new"))

    fun release(target: Pointer) {
        send(target, "release")
    }

    /** An NSString, valid until the end of the [onMainThread] task or of the [autoreleasePool] */
    fun string(value: String): Pointer =
        checkNotNull(send(classOf("NSString"), "stringWithUTF8String:", value.encodeToByteArray() + 0))

    /** The value of an NSString, null if it's an object of another class */
    fun stringValue(target: Pointer): String? =
        if (sendForBoolean(target, "isKindOfClass:", classOf("NSString"))) send(target, "UTF8String")?.getString(0, "UTF-8")
        else null

    fun bool(value: Boolean): Byte = if (value) 1 else 0

    /**
     * Defines a class with a single method, returning nothing
     * @param types the method's types in Objective-C's encoding
     */
    fun defineClass(name: String, method: String, types: String, implementation: Callback): Pointer {
        val newClass = function("objc_allocateClassPair").invokePointer(arrayOf(classOf("NSObject"), name, 0L))
        function("class_addMethod").invokeInt(arrayOf(newClass, selector(method), implementation, types))
        function("objc_registerClassPair").invokeVoid(arrayOf(newClass))
        return newClass
    }

    private fun function(name: String): Function = runtime.getFunction(name)
}

/** macOS' CGRect, passed by value */
@Structure.FieldOrder("x", "y", "width", "height")
internal open class CGRect(
    @JvmField var x: Double = 0.0,
    @JvmField var y: Double = 0.0,
    @JvmField var width: Double = 0.0,
    @JvmField var height: Double = 0.0,
) : Structure(), Structure.ByValue
