package me.jagajaga.persist.desktop

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.toArgb
import com.sun.jna.Pointer
import org.jetbrains.skiko.SkiaLayer
import java.awt.Color
import java.awt.Container
import java.awt.Frame
import java.awt.Window
import javax.swing.JComponent

/**
 * The Mac's own glass behind the sidebar, showing the desktop through it. It lies under everything the app draws,
 * so it shows wherever the app draws nothing (or something see-through).
 */
class MacBackdrop private constructor(private val window: Pointer, private val run: (() -> Unit) -> Unit) {
    enum class Kind {
        /** macOS 26 and later: NSGlassEffectView. */
        Glass,
        /** Before that: the blurred sidebar material. */
        Vibrancy,
        /** Nothing behind: draw the sidebar in its plain colour. */
        None,
    }

    @Volatile private var view: Pointer? = null

    /** The left [width] points of a window [height] points high. It follows the window's height by itself. */
    fun place(width: Double, height: Double) = run {
        val at = ObjC.Rect.ByValue(0.0, 0.0, width, height)
        val there = view
        if (there != null) ObjC.send(there, "setFrame:", at) else view = add(window, kind, at)
    }

    fun remove() = run {
        view?.let { ObjC.send(it, "removeFromSuperview"); ObjC.send(it, "release") }
        view = null
    }

    companion object {
        /** What this Mac has to offer; asked before the sidebar decides how to draw itself. */
        val kind: Kind by lazy {
            if (!System.getProperty("os.name").startsWith("Mac")) Kind.None
            else runCatching {
                when {
                    reducedTransparency() -> Kind.None
                    ObjC.type("NSGlassEffectView") != null -> Kind.Glass
                    ObjC.type("NSVisualEffectView") != null -> Kind.Vibrancy
                    else -> Kind.None
                }
            }.getOrDefault(Kind.None)
        }

        /** The owner asked macOS for solid panes (Accessibility > Display > Reduce transparency). */
        fun reducedTransparency(): Boolean =
            ObjC.yes(ObjC.send(ObjC.type("NSWorkspace")!!, "sharedWorkspace")!!, "accessibilityDisplayShouldReduceTransparency")

        /** Null when there is no glass or the window can't be made see-through: then the sidebar keeps its plain colour. */
        fun under(window: ComposeWindow): MacBackdrop? {
            if (kind == Kind.None || !seeThrough(window)) return null
            val handle = window.windowHandle.takeIf { it != 0L } ?: return null
            return MacBackdrop(Pointer(handle), ObjC::onMain).also { it.clear() }
        }

        /** For a check without a screen: straight on an NSWindow, on the calling thread. */
        internal fun on(nsWindow: Pointer): MacBackdrop = MacBackdrop(nsWindow) { it() }.also { it.clear() }

        /**
         * Java only lets a window without a title bar be see-through, and asks once, as the colour is set.
         * Needs --add-opens java.desktop/java.awt; without it nothing changes and this is false.
         */
        internal fun seeThrough(window: Window): Boolean = runCatching {
            val bare = Frame::class.java.getDeclaredField("undecorated").apply { isAccessible = true }
            val was = bare.getBoolean(window)
            bare.setBoolean(window, true)
            try { window.background = Color(androidx.compose.ui.graphics.Color.Transparent.toArgb(), true) } finally { bare.setBoolean(window, was) }
            clearAll(window)
            true
        }.getOrDefault(false)

        private fun clearAll(of: Container) {
            for (c in of.components) {
                if (c is SkiaLayer) c.transparency = true
                if (c is JComponent) c.isOpaque = false
                if (c is Container) clearAll(c)
            }
        }

        private fun add(window: Pointer, kind: Kind, at: ObjC.Rect.ByValue): Pointer {
            val content = ObjC.send(window, "contentView")!!
            val view = ObjC.send(ObjC.send(ObjC.type(if (kind == Kind.Glass) "NSGlassEffectView" else "NSVisualEffectView")!!, "alloc")!!, "initWithFrame:", at)!!
            if (kind == Kind.Vibrancy) {
                ObjC.send(view, "setMaterial:", SIDEBAR_MATERIAL)
                ObjC.send(view, "setBlendingMode:", BEHIND_WINDOW)
                ObjC.send(view, "setState:", FOLLOWS_WINDOW)
            }
            // Edge to edge: the window's own corners cut it.
            if (kind == Kind.Glass) ObjC.send(view, "setCornerRadius:", 0.0)
            ObjC.send(view, "setAutoresizingMask:", HEIGHT_FOLLOWS)
            ObjC.send(ObjC.send(content, "superview")!!, "addSubview:positioned:relativeTo:", view, BELOW, content)
            return view
        }

        private const val SIDEBAR_MATERIAL = 7L
        private const val BEHIND_WINDOW = 0L
        private const val FOLLOWS_WINDOW = 0L
        private const val HEIGHT_FOLLOWS = 16L
        private const val BELOW = -1L
    }

    private fun clear() = run {
        ObjC.send(window, "setOpaque:", 0.toByte())
        ObjC.send(window, "setBackgroundColor:", ObjC.send(ObjC.type("NSColor")!!, "clearColor"))
    }
}
