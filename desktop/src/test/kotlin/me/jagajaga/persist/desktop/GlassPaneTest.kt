package me.jagajaga.persist.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import me.jagajaga.persist.platform.LocalContainer
import me.jagajaga.persist.ui.Form
import me.jagajaga.persist.ui.LocalGlass
import me.jagajaga.persist.ui.PersistTheme
import me.jagajaga.persist.ui.Root
import me.jagajaga.persist.ui.chat.ScrollMemory
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * A chat in the Mac's window runs on under its glass bars, so nothing but its padding keeps
 * the last line out from under the message box, which grows as you type.
 */
@OptIn(ExperimentalTestApi::class, androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.test.InternalTestApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class GlassPaneTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun `the end of a chat is clear of the glass in a small window`() = clear(800, 600)
    @Test fun `the end of a chat is clear of the glass in a laptop's window`() = clear(1280, 820)
    @Test fun `the end of a chat is clear of the glass in a wide window`() = clear(1900, 1000)

    private fun clear(width: Int, height: Int) {
        val server = MockWebServer().apply { dispatcher = SwipeTest.Chats; start() }
        val app = DesktopApp(DesktopPaths(home = tmp.root, os = "Linux", env = emptyMap()))
        app.settings.server = server.url("/").toString().trimEnd('/')
        app.container.startGateway()
        Form.desktop = true
        ScrollMemory.put("b", ScrollMemory.Place(pinned = true, key = null, offset = 0))
        val owner = object : LifecycleOwner, ViewModelStoreOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
            override val viewModelStore = ViewModelStore()
        }
        try {
            SkikoComposeUiTest(width, height, kotlin.coroutines.EmptyCoroutineContext, Density(1f), null, kotlinx.coroutines.test.StandardTestDispatcher()).runTest {
                mainClock.autoAdvance = false
                setContent {
                    PersistTheme {
                        CompositionLocalProvider(LocalContainer provides app.container, LocalGlass provides SkiaGlass, LocalLifecycleOwner provides owner, LocalViewModelStoreOwner provides owner) {
                            Box(Modifier.fillMaxSize()) { Root(app.container) }
                        }
                    }
                }
                wait("Chat b")
                onAllNodes(hasText("Chat b").and(hasClickAction()))[0].performSemanticsAction(SemanticsActions.OnClick)
                wait("The end of b")
                settle()
                fun box(tag: String) = onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().single().let { it.positionInRoot to it.size }
                fun gap(): Float {
                    val end = onAllNodes(hasText("The end of b")).fetchSemanticsNodes().single()
                    val (bars, barsSize) = box("pane-bars")
                    assertTrue("below the tabs", end.positionInRoot.y >= bars.y + barsSize.height)
                    return box("pane-foot").first.y - (end.positionInRoot.y + end.size.height)
                }
                val rest = gap()
                assertTrue("the last line is just above the message box, not under it: $rest", rest in 0f..40f)
                val was = box("pane-foot").second.height
                onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performTextInput("one\ntwo\nthree\nfour\nfive")
                settle()
                assertTrue("the message box has grown", box("pane-foot").second.height > was + 40)
                assertEquals("the last line stays above it", rest, gap(), 1f)
                // Scrolled up, the rows do pass under the glass: that is what it is for. (A notch of the wheel is a smaller step on a Mac.)
                onAllNodes(isRoot())[0].performMouseInput { moveTo(Offset(width * 0.7f, height * 0.5f)); repeat(10) { scroll(-2f) } }
                settle()
                val foot = box("pane-foot").first.y
                val rows = onAllNodes(hasText("of b", substring = true)).fetchSemanticsNodes()
                assertTrue("a row lies under the message box", rows.any { it.positionInRoot.y + it.size.height > foot + 20 })
            }
        } finally {
            server.shutdown()
        }
    }

    /** Panes with glass are all made one way: their fades, room and backdrop come from GlassPane. */
    @Test
    fun `only GlassPane makes a backdrop`() {
        val ui = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/src/commonMain/kotlin") }.first { it.isDirectory }
        val made = ui.walkTopDown().filter { it.extension == "kt" && it.name != "Glass.kt" }.filter { "rememberBackdrop(" in it.readText() }.map { it.name }.toList()
        assertEquals(listOf("DeskShell.kt"), made)
    }

    private fun SkikoComposeUiTest.settle() = repeat(40) { runOnUiThread { mainClock.advanceTimeBy(50) }; Thread.sleep(15) }

    private fun SkikoComposeUiTest.wait(text: String) {
        for (i in 0 until 300) {
            if (onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()) return
            runOnUiThread { mainClock.advanceTimeBy(100) }
            Thread.sleep(15)
        }
        assertTrue("never on screen: $text", false)
    }
}
