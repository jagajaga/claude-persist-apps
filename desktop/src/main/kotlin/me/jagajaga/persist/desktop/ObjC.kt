package me.jagajaga.persist.desktop

import com.sun.jna.Callback
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure

/** Just enough of the Objective-C runtime to put a Mac view in the window. Only on a Mac; views only on its main thread. */
internal object ObjC {
    private val runtime by lazy { NativeLibrary.getInstance("objc") }
    private val system by lazy { NativeLibrary.getInstance("System") }
    private val message by lazy { runtime.getFunction("objc_msgSend") }

    /** An NSRect, in points from the bottom left. */
    @Structure.FieldOrder("x", "y", "width", "height")
    open class Rect(@JvmField var x: Double = 0.0, @JvmField var y: Double = 0.0, @JvmField var width: Double = 0.0, @JvmField var height: Double = 0.0) : Structure() {
        class ByValue(x: Double = 0.0, y: Double = 0.0, width: Double = 0.0, height: Double = 0.0) : Rect(x, y, width, height), Structure.ByValue
    }

    /** Null where this macOS has no such class. */
    fun type(name: String): Pointer? = runtime.getFunction("objc_getClass").invokePointer(arrayOf(name))

    fun selector(name: String): Pointer = runtime.getFunction("sel_registerName").invokePointer(arrayOf(name))

    fun send(to: Pointer, what: String, vararg with: Any?): Pointer? = message.invokePointer(arrayOf(to, selector(what), *with))

    fun yes(to: Pointer, what: String, vararg with: Any?): Boolean =
        ((message.invoke(Byte::class.javaObjectType, arrayOf(to, selector(what), *with)) as Byte).toInt() and 0xFF) != 0

    fun number(to: Pointer, what: String): Long = message.invokeLong(arrayOf(to, selector(what)))

    fun knows(whom: Pointer, what: String): Boolean = yes(whom, "respondsToSelector:", selector(what))

    fun string(text: String): Pointer = send(type("NSString")!!, "stringWithUTF8String:", text)!!

    private interface Work : Callback {
        @Suppress("unused") fun invoke(context: Pointer?)
    }

    /** Held until the main thread has run them: native code keeps no reference the JVM can see. */
    private val waiting = java.util.Collections.synchronizedSet(mutableSetOf<Callback>())

    /** Never waits: the main thread may be waiting for the thread this is called from. */
    fun onMain(work: () -> Unit) {
        lateinit var callback: Work
        callback = object : Work {
            override fun invoke(context: Pointer?) {
                runCatching(work).onFailure { System.err.println("window glass: $it") }
                // Let go once this call has returned to native code, not while it is still in it.
                java.util.concurrent.CompletableFuture.delayedExecutor(1, java.util.concurrent.TimeUnit.SECONDS).execute { waiting.remove(callback) }
            }
        }
        waiting.add(callback)
        system.getFunction("dispatch_async_f").invokeVoid(arrayOf(system.getGlobalVariableAddress("_dispatch_main_q"), null, callback))
    }
}
