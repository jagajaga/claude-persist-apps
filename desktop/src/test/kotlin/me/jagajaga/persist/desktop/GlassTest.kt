package me.jagajaga.persist.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import me.jagajaga.persist.ui.Form
import me.jagajaga.persist.ui.LocalGlass
import me.jagajaga.persist.ui.Palette
import me.jagajaga.persist.ui.ThemeChoice
import me.jagajaga.persist.ui.glass
import me.jagajaga.persist.ui.rememberBackdrop
import me.jagajaga.persist.ui.seenThroughGlass
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class GlassTest {
    private fun bitmap(scene: ImageComposeScene, at: Long) = Bitmap.makeFromImage(scene.render(at * 16_000_000))
    private fun Bitmap.red(x: Int, y: Int) = getColor(x, y) shr 16 and 0xFF
    private fun Bitmap.blue(x: Int, y: Int) = getColor(x, y) and 0xFF

    /** Red above, blue below, scrolled under a pane that sits in a layer of its own, as a screen's transitions make. */
    private fun scene(scroll: ScrollState, density: Float = 2f) = ImageComposeScene(400, 400, Density(density)) {
        CompositionLocalProvider(LocalGlass provides SkiaGlass) {
            val behind = rememberBackdrop(Color.White)
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().seenThroughGlass(behind).verticalScroll(scroll)) {
                    Box(Modifier.fillMaxWidth().height(100.dp).background(Color.Red))
                    Box(Modifier.fillMaxWidth().height(900.dp).background(Color.Blue))
                }
                Box(Modifier.graphicsLayer { }) { Box(Modifier.offset(20.dp, 30.dp).size(120.dp, 40.dp).glass(behind, 20.dp)) }
            }
        }
    }

    @Test
    fun `glass shows what is under it, in the same frame it moved`() {
        val scroll = ScrollState(0)
        scene(scroll).use { s ->
            var red = 0
            var blue = 0
            // Down over the line between the colours and back, a little each frame.
            for (f in 0..40) {
                scroll.dispatchRawDelta(if (f < 20) 20f else -20f)
                // As the window's own thread does; without it another thread may, in the middle of a frame.
                Snapshot.sendApplyNotifications()
                val b = bitmap(s, f.toLong())
                val redBehind = b.red(380, 100) > b.blue(380, 100)
                // On the line itself it is both.
                if ((80..120).any { (b.red(380, it) > b.blue(380, it)) != redBehind }) continue
                if (redBehind) red++ else blue++
                assertEquals("frame $f", redBehind, b.red(160, 100) > b.blue(160, 100) + 60)
            }
            assertTrue("saw both: $red, $blue", red > 5 && blue > 5)
            // Glass that asks for itself to be redrawn would keep the whole window drawing for ever.
            val drawnAgain = (41L..60L).count { s.render(it * 16_000_000); s.hasInvalidations() }
            assertEquals("frames drawn with nothing moving", 0, drawnAgain)
        }
    }

    @Test
    fun `it bends where its own edge is and leaves the rest alone`() {
        val scroll = ScrollState(0)
        scene(scroll).use { s ->
            scroll.dispatchRawDelta(90f) // the colours meet at y = 110 px, the pane spans 60..140
            val b = (0L..3L).map { bitmap(s, it) }.last()
            // Away from it, a hard line exactly where it was.
            assertEquals(0xFFFF0000.toInt(), b.getColor(380, 109))
            assertEquals(0xFF0000FF.toInt(), b.getColor(380, 110))
            // Inside, softened over the line.
            assertTrue("${b.blue(160, 106)} ${b.red(160, 114)}", b.blue(160, 106) in 130..240 && b.red(160, 114) in 130..240)
            assertTrue("one colour fades into the other", b.red(160, 106) > b.red(160, 110) && b.red(160, 110) > b.red(160, 114))
        }
    }

    /** SHOTS=<folder> [SHOTS_THEME] [SHOTS_WIDTH]: the made-up chat under glass, and without it. */
    @Test
    fun picture() {
        val dir = System.getenv("SHOTS")?.let(::File)
        assumeTrue("only when asked for", dir != null)
        val width = System.getenv("SHOTS_WIDTH")?.toInt() ?: 1280
        val desktop = Form.desktop
        Form.desktop = true
        for (theme in ThemeChoice.entries) {
            Palette.theme = theme
            val state = LazyListState(1, 62)
            ImageComposeScene(width * 2, 820 * 2, Density(2f)) { GlassScene(state) }.use { s ->
                repeat(4) { s.render(it * 16_000_000L) }
                File(dir, "glass-$width-${theme.id}.png").writeBytes(s.render(80_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
        Palette.theme = ThemeChoice.Light
        Form.desktop = desktop
    }
}
