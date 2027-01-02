package me.jagajaga.persist.desktop

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import kotlinx.coroutines.Dispatchers
import me.jagajaga.persist.ui.Form
import me.jagajaga.persist.ui.Palette
import me.jagajaga.persist.ui.ThemeChoice
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Color
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import java.io.File

/**
 * What a unit test can't check, run by hand with this file's class:
 * `views` (a Mac, -XstartOnFirstThread): the Mac's glass goes under a real NSWindow's content;
 * `gpu <folder>` (a Mac): what the glass costs on its graphics chip while scrolling, and a picture drawn there;
 * `window` (any screen, --add-opens java.desktop/java.awt=ALL-UNNAMED): Java lets a titled window be see-through.
 */
object GlassCheck {
    @JvmStatic
    fun main(args: Array<String>) {
        when (args[0]) {
            "views" -> views()
            "gpu" -> gpu(File(args[1]))
            "window" -> window()
        }
        System.exit(0)
    }

    private fun name(of: Pointer) = ObjC.send(ObjC.send(of, "description")!!, "UTF8String")!!.getString(0)

    private fun views() {
        NativeLibrary.getInstance("AppKit")
        ObjC.send(ObjC.type("NSApplication")!!, "sharedApplication")
        println("kind ${MacBackdrop.kind}, reduced transparency ${MacBackdrop.reducedTransparency()}")
        val window = ObjC.send(
            ObjC.send(ObjC.type("NSWindow")!!, "alloc")!!, "initWithContentRect:styleMask:backing:defer:",
            ObjC.Rect.ByValue(0.0, 0.0, 1280.0, 820.0), 1L or 2L or 4L or 8L or (1L shl 15), 2L, 0.toByte(),
        )!!
        fun tree(label: String) {
            val all = ObjC.send(ObjC.send(ObjC.send(window, "contentView")!!, "superview")!!, "subviews")!!
            println("$label: opaque ${ObjC.yes(window, "isOpaque")}")
            for (i in 0 until ObjC.number(all, "count")) println("   ${name(ObjC.send(all, "objectAtIndex:", i)!!)}")
        }
        tree("before")
        val under = MacBackdrop.on(window)
        under.place(268.0, 820.0)
        tree("placed")
        under.place(300.0, 820.0)
        ObjC.send(window, "setContentSize:", *arrayOf(1000.0, 600.0))
        tree("wider, window 600 high")
        under.remove()
        tree("removed")
    }

    private fun window() {
        javax.swing.SwingUtilities.invokeAndWait {
            val w = ComposeWindow()
            w.setSize(600, 400)
            w.setContent { }
            w.isVisible = true
            println("see-through ${MacBackdrop.seeThrough(w)}, background ${w.background}, alpha ${w.background.alpha}, still titled ${!w.isUndecorated}")
        }
    }

    @OptIn(InternalComposeUiApi::class)
    private fun gpu(dir: File) {
        val metal = NativeLibrary.getInstance("Metal")
        val device = metal.getFunction("MTLCreateSystemDefaultDevice").invokePointer(emptyArray())
        val queue = ObjC.send(device, "newCommandQueue")!!
        val context = DirectContext.makeMetal(Pointer.nativeValue(device), Pointer.nativeValue(queue))
        Form.desktop = true
        Palette.theme = ThemeChoice.VsDark
        for ((w, h) in listOf(900 to 820, 1280 to 820, 2560 to 1400)) for (glass in listOf(false, true)) {
            val state = LazyListState(1, 62)
            val surface = Surface.makeRenderTarget(context, false, ImageInfo.makeN32Premul(w * 2, h * 2))
            val scene = CanvasLayersComposeScene(Density(2f), size = IntSize(w * 2, h * 2), coroutineContext = Dispatchers.Unconfined)
            scene.setContent { GlassScene(state, glass) }
            val times = (0 until 400).map { frame ->
                state.dispatchRawDelta(if (frame % 200 < 100) 14f else -14f)
                val from = System.nanoTime()
                surface.canvas.clear(Color.WHITE)
                scene.render(surface.canvas.asComposeCanvas(), frame * 16_666_667L)
                val recorded = System.nanoTime()
                surface.flushAndSubmit(syncCpu = true)
                recorded - from to System.nanoTime() - from
            }.drop(100)
            fun ms(of: List<Long>, part: Double) = "%.2f".format(of.sorted()[(of.size * part).toInt()] / 1e6)
            println("${w}x$h ${if (glass) "glass" else "plain"}: whole frame median ${ms(times.map { it.second }, 0.5)} ms, p95 ${ms(times.map { it.second }, 0.95)}, slowest ${ms(times.map { it.second }, 0.999)}; its CPU part median ${ms(times.map { it.first }, 0.5)}")
            if (glass) File(dir, "gpu-$w.png").writeBytes(Image.makeFromBitmap(Bitmap().apply { allocPixels(surface.imageInfo); check(surface.readPixels(this, 0, 0)) }).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            scene.close()
        }
    }
}
