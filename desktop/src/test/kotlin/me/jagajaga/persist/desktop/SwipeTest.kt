package me.jagajaga.persist.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.jagajaga.persist.platform.LocalContainer
import me.jagajaga.persist.ui.Form
import me.jagajaga.persist.ui.PersistTheme
import me.jagajaga.persist.ui.Root
import me.jagajaga.persist.ui.chat.ScrollMemory
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream

/** Swiping to the next chat on a phone: what slides in is already where it will stay. */
@OptIn(ExperimentalTestApi::class, androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.test.InternalTestApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SwipeTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun `a small phone`() = swipe(360, 740)
    @Test fun `a large phone`() = swipe(412, 892)

    private fun swipe(width: Int, height: Int) {
        val server = MockWebServer().apply { dispatcher = Chats; start() }
        val app = DesktopApp(DesktopPaths(home = tmp.root, os = "Linux", env = emptyMap()))
        app.settings.server = server.url("/").toString().trimEnd('/')
        app.container.startGateway()
        me.jagajaga.persist.notify.AppVisibility.visible = true
        Form.desktop = false
        for (id in listOf("a", "b", "c")) ScrollMemory.put(id, ScrollMemory.Place(pinned = true, key = null, offset = 0))
        val owner = object : LifecycleOwner, ViewModelStoreOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
            override val viewModelStore = ViewModelStore()
        }
        try {
            SkikoComposeUiTest(width * 2, height * 2, kotlin.coroutines.EmptyCoroutineContext, Density(2f), null, kotlinx.coroutines.test.StandardTestDispatcher()).runTest {
                mainClock.autoAdvance = false
                setContent {
                    PersistTheme {
                        CompositionLocalProvider(LocalContainer provides app.container, LocalLifecycleOwner provides owner, LocalViewModelStoreOwner provides owner) {
                            Box(Modifier.fillMaxSize()) { Root(app.container) }
                        }
                    }
                }
                wait("Chat b")
                app.container.store.setTabs(listOf("a", "b", "c"))
                onAllNodes(hasText("Chat a").and(hasClickAction()))[0].performSemanticsAction(SemanticsActions.OnClick)
                wait("The end of a")
                settle()
                fun at(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y
                fun go(from: String, to: String, line: String): List<Float?> {
                    assertTrue("$to waits beside $from, unread", app.container.store.isOpen(from) && !app.container.store.isOpen(to))
                    val seen = mutableListOf<Float?>()
                    fun frames(n: Int) = repeat(n) {
                        runOnUiThread { mainClock.advanceTimeBy(16) }
                        Thread.sleep(8)
                        seen += at(line)
                    }
                    val back = to < from
                    val root = onAllNodes(isRoot())[0]
                    val step = Offset(width * 2 / 24f * if (back) 1 else -1, 0f)
                    root.performTouchInput { down(Offset(if (back) width * 0.2f else width * 1.8f, height.toFloat())) }
                    repeat(18) { root.performTouchInput { moveBy(step) }; frames(1) }
                    root.performTouchInput { up() }
                    frames(90)
                    assertTrue("$to is the one you look at", app.container.store.isOpen(to) && !app.container.store.isOpen(from))
                    assertTrue("$from -> $to jumped at $width: ${seen.runs()}", seen.distinct().size == 1 && seen[0] != null)
                    return seen
                }
                go("a", "b", "The end of b")
                go("b", "c", "The end of c")
                // Left further up, a chat is found where it was, from two chats away too.
                repeat(3) { onAllNodes(isRoot())[0].performTouchInput { swipeDown(height * 0.5f, height * 1.3f, 200) }; settle() }
                val line = (1..30).map { "Line $it of c, long enough that it takes up more than one line on the screen of a phone." }.first { l -> at(l)?.let { it > height * 0.5f && it < height } == true }
                val was = at(line)
                go("c", "b", "The end of b")
                go("b", "a", "The end of a")
                go("a", "b", "The end of b")
                assertTrue("c moved at $width: $was, then ${at(line)}", go("b", "c", line)[0] == was)
            }
        } finally {
            Form.desktop = true
            server.shutdown()
        }
    }

    private fun List<Float?>.runs(): String {
        val out = mutableListOf<Pair<Float?, Int>>()
        for (x in this) if (out.lastOrNull()?.first == x && out.isNotEmpty()) out[out.size - 1] = x to out.last().second + 1 else out += x to 1
        return out.joinToString(" ") { "${it.first}x${it.second}" }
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

    /** Three long chats ending in pictures; the middle one is at work. The server takes its time, as a real one. */
    internal object Chats : Dispatcher() {
        private val png = ByteArrayOutputStream().also { javax.imageio.ImageIO.write(BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()

        override fun dispatch(request: RecordedRequest): MockResponse {
            if (request.getHeader("Upgrade") == null) {
                Thread.sleep(60)
                return MockResponse().setHeader("Content-Type", "image/png").setBody(okio.Buffer().write(png))
            }
            return MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {}
                override fun onMessage(webSocket: WebSocket, text: String) {
                    val req = Json.parseToJsonElement(text).jsonObject
                    val op = req["op"]!!.jsonPrimitive.content
                    val chat = req["sessionId"]?.jsonPrimitive?.content ?: ""
                    if (op == "attach") Thread.sleep(40)
                    webSocket.send("""{"kind":"response","id":${req["id"]!!.jsonPrimitive.int},"ok":true,"result":${answer(op, chat)}}""")
                }
            })
        }

        private fun answer(op: String, chat: String) = when (op) {
            "hello" -> """{"version":"1.0.204"}"""
            "listSessions" -> listOf("a", "b", "c").joinToString(",", "[", "]") { """{"id":"$it","title":"Chat $it","cwd":"/home/dev/$it","status":"${if (it == "b") "running" else "idle"}","model":"opus","createdAt":1,"lastActivityAt":${System.currentTimeMillis()},"eventCount":40}""" }
            "attach", "history" -> """{"hasEarlier":false,"events":${events(chat)}}"""
            "workPlaces" -> """{"places":[]}"""
            else -> if (op.startsWith("list")) "[]" else "null"
        }

        private fun events(chat: String): String {
            val said = (1..30).map { """"type":"assistant_text","text":"Line $it of $chat, long enough that it takes up more than one line on the screen of a phone."""" }
            val seen = (1..3).flatMap { listOf(""""type":"tool_use","toolName":"Read","toolUseId":"$chat$it","input":{"file_path":"/shots/$chat$it.png"}""", """"type":"tool_result","toolUseId":"$chat$it","summary":"ok","isError":false""") }
            return (listOf(""""type":"user_message","text":"Go on with $chat"""") + said + seen + """"type":"assistant_text","text":"The end of $chat"""")
                .mapIndexed { i, e -> """{"seq":${i + 1},"ts":${1_700_000_000_000 + i},"event":{$e}}""" }.joinToString(",", "[", "]")
        }
    }
}
