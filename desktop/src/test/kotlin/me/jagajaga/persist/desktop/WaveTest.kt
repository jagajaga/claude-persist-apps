package me.jagajaga.persist.desktop

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import me.jagajaga.persist.ui.PersistTheme
import me.jagajaga.persist.ui.WaveLine
import org.junit.Assert.assertEquals
import org.junit.Test

/** The wave of work under way: it flows in an open chat, and stands still in a list. */
@OptIn(ExperimentalTestApi::class)
class WaveTest {
    /** How many different pictures half a second shows. */
    private fun pictures(moving: Boolean): Int {
        val seen = mutableSetOf<Int>()
        runComposeUiTest {
            mainClock.autoAdvance = false
            setContent { PersistTheme { WaveLine(null, Modifier.width(120.dp).testTag("wave").background(Color.White), moving) } }
            repeat(5) {
                mainClock.advanceTimeBy(100)
                val map = onNodeWithTag("wave").captureToImage().toPixelMap()
                seen += (0 until map.height).flatMap { y -> (0 until map.width).map { x -> map[x, y] } }.hashCode()
            }
        }
        return seen.size
    }

    @Test fun `in an open chat it flows`() = assertEquals(5, pictures(moving = true))

    @Test fun `in a list it stands still`() = assertEquals(1, pictures(moving = false))
}
