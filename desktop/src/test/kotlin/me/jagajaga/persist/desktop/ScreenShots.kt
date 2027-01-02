package me.jagajaga.persist.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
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
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.jagajaga.persist.platform.LocalContainer
import me.jagajaga.persist.ui.Form
import me.jagajaga.persist.ui.Palette
import me.jagajaga.persist.ui.PersistTheme
import me.jagajaga.persist.ui.Root
import me.jagajaga.persist.ui.ThemeChoice
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Pictures of every screen with made-up chats, for a person to look at and for
 * the README, only when asked for: SHOTS=<folder> [SHOTS_THEME=light|dark]
 * [SHOTS_WIDTH=<dp>] [SHOTS_HEIGHT=<dp>] [SHOTS_FONT=<sp scale>]
 * [SHOTS_LOOK=expressive|one-ui]. From 600 dp it
 * is the desktop's window, below that a phone.
 */
@OptIn(ExperimentalTestApi::class, androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.test.InternalTestApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScreenShots {
    @get:Rule val tmp = TemporaryFolder()

    private val dir = System.getenv("SHOTS")?.let(::File)
    private val theme = ThemeChoice.of(System.getenv("SHOTS_THEME") ?: "light")
    private val width = System.getenv("SHOTS_WIDTH")?.toInt() ?: 412
    private val height = System.getenv("SHOTS_HEIGHT")?.toInt() ?: 892
    private val fontScale = System.getenv("SHOTS_FONT")?.toFloat() ?: 1f
    private val scale = 2

    @Test
    fun shots() {
        assumeTrue("only when asked for", dir != null)
        dir!!.mkdirs()
        val server = MockWebServer().apply { dispatcher = MadeUpServer; start() }
        val app = DesktopApp(DesktopPaths(home = tmp.root, os = "Linux", env = emptyMap()))
        app.settings.server = server.url("/").toString().trimEnd('/')
        app.container.startGateway()
        Palette.theme = theme
        me.jagajaga.persist.notify.AppVisibility.visible = true
        Form.desktop = width >= 600
        Form.look = me.jagajaga.persist.ui.Look.of(System.getenv("SHOTS_LOOK"))
        if (!Form.desktop) Form.expressiveFont = phoneFont()
        val owner = object : LifecycleOwner, ViewModelStoreOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
            override val viewModelStore = ViewModelStore()
        }
        try {
            // Its work is queued, as a real main thread queues it: run on the spot, a scroll lands inside the layout that asked for it.
            SkikoComposeUiTest(width * scale, height * scale, kotlin.coroutines.EmptyCoroutineContext, Density(scale.toFloat(), fontScale), null, kotlinx.coroutines.test.StandardTestDispatcher()).runTest {
                mainClock.autoAdvance = false
                setContent {
                    PersistTheme {
                        CompositionLocalProvider(
                            me.jagajaga.persist.ui.LocalGlass provides SkiaGlass,
                            LocalContainer provides app.container,
                            LocalLifecycleOwner provides owner,
                            LocalViewModelStoreOwner provides owner,
                            LocalDensity provides Density(scale.toFloat(), fontScale),
                        ) { Box(Modifier.fillMaxSize()) { Root(app.container) } }
                    }
                }
                wait(hasText("Garden planner"))
                if (Form.desktop) desktop(app.container) else phone()
            }
        } finally {
            Form.desktop = true
            server.shutdown()
        }
    }

    /** The same made-up server on a port, for the real app in an emulator: SHOTS_SERVE=<port>, until stopped. */
    @Test
    fun serve() {
        val port = System.getenv("SHOTS_SERVE")?.toInt()
        assumeTrue("only when asked for", port != null)
        MockWebServer().apply { dispatcher = MadeUpServer; start(java.net.InetAddress.getByName("127.0.0.1"), port!!) }
        Thread.sleep(Long.MAX_VALUE)
    }

    private fun SkikoComposeUiTest.phone() {
        settle(); shot("chats")
        tap(named("Feed")); wait(hasText("Reply")); shot("feed")
        tap(named("Files")); wait(hasText("photos")); shot("files")
        tap(named("Server")); wait(hasText("gradle")); wait(hasText("Codex Pro")); shot("server")
        tap(hasText("postgres")); settle(); shot("process")
        tap(hasText("Cancel")); settle()
        down(); shot("server-end")
        tap(hasContentDescription("New chat")); settle(); shot("new")
        tap(hasContentDescription("Back")); settle()
        tap(hasContentDescription("Settings")); settle(); shot("settings")
        for (i in 1..4) { down(); shot("settings-$i") }
        tap(hasContentDescription("Back")); settle()
        tap(named("Chats")); settle()
        tap(hasText("Faster search")); wait(hasText("Timing each query", substring = true)); settle(); shot("chat-codex")
        tap(hasContentDescription("Back")); settle()
        tap(hasText("Garden planner")); wait(hasText("slow connection", substring = true)); settle(); shot("chat")
        onAllNodes(hasSetTextAction())[0].performTextInput("And add a test for a lost connection, then tell me how long a slow upload takes now"); settle(); shot("chat-typing")
        tap(hasContentDescription("Tasks", substring = true)); wait(hasText("Main agent’s note")); settle(); shot("tasks")
        tap(hasText("Photo uploads")); wait(hasText("Retry test", substring = true)); settle(); shot("task-open")
        tap(hasContentDescription("Chat")); settle()
        tap(hasText("opus", substring = true, ignoreCase = true)); settle(); shot("options")
    }

    private fun SkikoComposeUiTest.desktop(c: me.jagajaga.persist.Container) {
        settle(); shot("empty")
        tap(hasText("Garden planner")); wait(hasText("slow connection", substring = true)); settle(); shot("chat")
        tap(hasContentDescription("Tasks", substring = true).or(hasText("Tasks"))); wait(hasText("Main agent’s note")); settle(); shot("tasks")
        tap(hasText("Photo uploads")); wait(hasText("Retry test", substring = true)); settle(); shot("task-open")
        tap(hasText("Retry test on a slow network")); settle(); shot("agent")
        tap(hasContentDescription("Back to tasks")); settle()
        tap(hasText("Last reply")); settle(); shot("talk")
        tap(hasContentDescription("Chat").or(hasText("Chat"))); settle()
        onAllNodes(isRoot())[0].performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(width * 0.7f, height * 0.5f)); scroll(-2.5f) }; settle(); shot("chat-up")
        onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performTextInput("And add a test for a lost connection, then tell me how long a slow upload takes now"); settle(); shot("chat-typing")
        tap(hasText("opus").and(hasText("·").not())); settle(); shot("options")
        runOnUiThread { c.commands.tryEmit(me.jagajaga.persist.AppCommand.Settings) }; settle()
        for (chat in listOf("Trip planner", "Faster search")) { tap(hasText(chat)); settle() }
        shot("chat-codex")
        for (place in listOf("Feed", "Files", "Server")) {
            tap(hasContentDescription(place).or(hasText(place))); settle(); shot(place.lowercase())
            if (place == "Files") { tap(hasText("Queue.kt")); settle(); shot("code"); tap(hasContentDescription("Back")); settle() }
        }
        // From the menu bar, or ⌘, there.
        runOnUiThread { c.commands.tryEmit(me.jagajaga.persist.AppCommand.Settings) }; settle(); shot("settings")
        tap(hasText("Garden planner")); settle(); tap(hasText("Tasks")); settle()
        // Opened above, and still so.
        if (onAllNodes(hasText("Show in chat")).fetchSemanticsNodes().isEmpty()) tap(hasText("Photo uploads"))
        tap(hasText("Show in chat")); settle(); shot("moment")
    }

    /** One look writes a place's name under its icon, the other only says it. */
    private fun named(place: String) = hasContentDescription(place).or(hasText(place))

    private fun SkikoComposeUiTest.tap(what: SemanticsMatcher) { val one = what.and(hasClickAction())
        wait(one)
        // The action itself, as it runs on the main thread, which going to another screen insists on.
        onAllNodes(one)[0].performSemanticsAction(SemanticsActions.OnClick)
        runOnUiThread { mainClock.advanceTimeBy(100) } }

    /** The mouse wheel, as performScrollTo waits for a rest that never comes while something moves. */
    private fun SkikoComposeUiTest.down() {
        onAllNodes(isRoot())[0].performMouseInput { moveTo(center); scroll(8f) }
        settle()
    }

    /** The made-up server answers on threads of its own, so real time has to pass as well. */
    private fun SkikoComposeUiTest.settle() = repeat(30) { runOnUiThread { mainClock.advanceTimeBy(100) }; Thread.sleep(15) }

    private fun SkikoComposeUiTest.wait(what: SemanticsMatcher) {
        for (i in 0 until 300) {
            if (onAllNodes(what).fetchSemanticsNodes().isNotEmpty()) return
            runOnUiThread { mainClock.advanceTimeBy(100) }
            Thread.sleep(15)
        }
        shot("missing")
        assertTrue("never on screen: ${what.description}", false)
    }

    private fun SkikoComposeUiTest.shot(name: String) {
        javax.imageio.ImageIO.write(captureToImage().toAwtImage(), "png", File(dir, "$width-${if (Form.desktop) "desk" else Form.look.id}-${theme.id}-$name.png"))
    }

    private fun phoneFont(): FontFamily {
        val fonts = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "app/src/main/res/font") }.first { it.isDirectory }
        fun of(name: String, weight: FontWeight) = Font(File(fonts, "google_sans_flex_$name.ttf"), weight)
        return FontFamily(of("regular", FontWeight.Normal), of("medium", FontWeight.Medium), of("semibold", FontWeight.SemiBold), of("bold", FontWeight.Bold))
    }
}

/** Answers as the daemon would for somebody who does not exist. */
private object MadeUpServer : Dispatcher() {
    private val now = System.currentTimeMillis()
    private const val MIN = 60_000L
    private const val GB = 1073741824L

    override fun dispatch(request: RecordedRequest) = MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {}
        override fun onMessage(webSocket: WebSocket, text: String) {
            val req = Json.parseToJsonElement(text).jsonObject
            val id = req["id"]!!.jsonPrimitive.int
            val chat = req["sessionId"]?.jsonPrimitive?.content ?: ""
            webSocket.send("""{"kind":"response","id":$id,"ok":true,"result":${answer(req["op"]!!.jsonPrimitive.content, chat, req["theme"]?.jsonPrimitive?.contentOrNull)}}""")
            if (req["op"]!!.jsonPrimitive.content == "attach" && chat == "s0") {
                webSocket.send("""{"kind":"agents","sessionId":"s0","agents":[{"id":"a1","description":"Retry test on a slow network"},{"id":"a2","description":"Review of the queue"}]}""")
            }
        }
    })

    private val source = """
        package garden.upload

        import garden.net.Api
        import garden.net.NetworkError
        import kotlinx.coroutines.delay
        import kotlin.time.Duration.Companion.seconds

        /** Photos waiting to go up, sent one at a time, each exactly once. */
        class Queue(private val api: Api, private val store: Store) {

            /** One photo. [key] stays the same however often it is tried. */
            data class Item(val key: String, val path: String, val attempt: Int = 0)

            suspend fun drain() {
                while (true) {
                    val item = store.next() ?: return
                    if (send(item)) store.remove(item) else retry(item)
                }
            }

            private suspend fun send(item: Item): Boolean = try {
                api.upload(item.path, key = item.key)
                true
            } catch (e: NetworkError) {
                false
            }

            /** The first try may have arrived although its answer was lost, so ask before sending again. */
            private suspend fun retry(item: Item) {
                if (api.has(item.key)) {
                    store.remove(item)
                    return
                }
                delay(minOf(60, 1 shl item.attempt).seconds)
                store.update(item.copy(attempt = item.attempt + 1))
            }
        }
    """.trimIndent()

    /** As the server colours it, near enough: comments, strings, numbers and Kotlin's words. */
    private fun coloured(dark: Boolean): String {
        val part = Regex("""(/\*\*.*)|("[^"]*")|\b(\d+)\b|\b(package|import|class|private|val|data|suspend|fun|while|true|false|return|if|else|try|catch)\b""")
        val inks = if (dark) listOf("#6A9955", "#CE9178", "#B5CEA8", "#569CD6") else listOf("#008000", "#A31515", "#098658", "#0000FF")
        fun span(text: String, ink: String?) = "[${kotlinx.serialization.json.JsonPrimitive(text)},${ink?.let { "\"$it\"" }},0]"
        val lines = source.lines().joinToString(",", "[", "]") { line ->
            var at = 0
            val spans = mutableListOf<String>()
            for (m in part.findAll(line)) {
                spans += span(line.substring(at, m.range.first), null)
                spans += span(m.value, inks[m.groupValues.drop(1).indexOfFirst { it.isNotEmpty() }])
                at = m.range.last + 1
            }
            (spans + span(line.substring(at), null)).joinToString(",", "[", "]")
        }
        return """{"language":"kotlin","fg":"${if (dark) "#D4D4D4" else "#000000"}","bg":"${if (dark) "#1E1E1E" else "#FFFFFF"}","lines":$lines}"""
    }

    private fun answer(op: String, chat: String, theme: String?): String = when (op) {
        "fsHighlight" -> coloured(theme == "dark-vs")
        "hello" -> """{"version":"1.0.203"}"""
        "listSessions" -> sessions
        "chatHeads" -> """[{"sessionId":"s0","line":"Testing","progress":0.7,"ask":"Send the fix to beta first?","askedAt":$now},{"sessionId":"s1","line":"Finding the cause","progress":0.35}]"""
        "attach", "history" -> """{"events":${if (chat == "s1") search else garden},"hasEarlier":false}"""
        "agentLog" -> """{"events":$garden}"""
        "feed" -> feed
        "watchBoard" -> if (chat == "s0") board else "null"
        "talk" -> """{"replies":[{"seq":30,"at":${now - 4 * MIN},"text":"Fixed. Carrying on with the rest."}],"asked":[],"activity":{"running":true,"agents":4,"byTask":{"uploads":2,"search":2},"work":{"uploads":{"agents":2,"stages":{"Test":2}},"search":{"agents":2,"stages":{"Find cause":2}},"guide":{"main":true,"stages":{}}}}}"""
        "boardAgents" -> """[{"id":"a1","description":"Retry test on a slow network","task":"uploads","stage":"Test","startedAt":${now - 6 * MIN},"steps":14,"lastTool":"Bash"},{"id":"a2","description":"Review of the queue","task":"uploads","stage":"Test","startedAt":${now - 2 * MIN},"steps":5,"lastTool":"Read"}]"""
        "serverStats" -> """{"cpuPercent":14,"cores":16,"load":[0.8,0.7,0.6],"memory":{"totalBytes":${29.8 * GB},"availableBytes":${19.6 * GB}},"swap":{"totalBytes":${8 * GB},"freeBytes":${8 * GB}},"disk":{"path":"/","totalBytes":${512L * GB},"freeBytes":${201L * GB}},"uptimeSeconds":1030000,"processes":312,"network":{"rxBytesPerSec":18432,"txBytesPerSec":4096},"tokens":{"lastMinute":{"input":4000,"cacheWrite":20000,"cacheRead":400000,"output":3000,"processed":27000},"lastHour":{"input":90000,"cacheWrite":800000,"cacheRead":21000000,"output":60000,"processed":950000},"calls":{"lastMinute":9,"lastHour":410},"minuteBySession":{"s0":27000,"s1":9000},"bySession":[{"sessionId":"s0","processed":98000},{"sessionId":"s1","processed":41000}]}}"""
            .replace(Regex("(\\d+\\.\\d+E\\d+)")) { it.value.toDouble().toLong().toString() }
        "processes" -> """{"total":312,"orphans":{"count":0,"rssBytes":0},"processes":[${
            listOf(Triple("gradle", 31, 2.1), Triple("node", 6, 0.4), Triple("chrome", 4, 0.9), Triple("postgres", 2, 0.3), Triple("caddy", 1, 0.1), Triple("sshd", 0, 0.1), Triple("rsync", 0, 0.1), Triple("cron", 0, 0.1), Triple("bash", 0, 0.1))
                .mapIndexed { i, (name, cpu, gb) -> """{"pid":${4100 + i},"user":"dev","cpuPercent":$cpu,"rssBytes":${(gb * GB).toLong()},"ageSeconds":${3600 * (i + 1)},"command":"/usr/bin/$name --serve","protected":${name == "sshd"}}""" }.joinToString(",")
        }]}"""
        "listAccounts" -> """[{"name":"work","configDir":"/home/dev/.claude-accounts/work","active":true,"email":"sam@example.com","reservePercent":0,"lastUsage":{"at":$now,"windows":{"five_hour":{"utilization":51,"resetsAt":${now + 130 * MIN}},"seven_day":{"utilization":41,"resetsAt":${now + 4000 * MIN}}}}},{"name":"personal","configDir":"/home/dev/.claude-accounts/personal","email":"sam@example.org","reservePercent":20,"lastUsage":{"at":$now,"windows":{"five_hour":{"utilization":94},"seven_day":{"utilization":63}}}}]"""
        "listCodexAccounts" -> """[{"name":"Codex Pro","configDir":"/home/dev/.codex-pro","active":true,"signedIn":true,"plan":"pro","lastUsage":{"at":$now,"limits":[{"window":"five_hour","usedPercent":22},{"window":"weekly","usedPercent":30}]}}]"""
        "codexStatus" -> """{"installed":true,"signedIn":true,"plan":"pro"}"""
        "geminiStatus" -> """{"installed":true,"signedIn":true,"email":"sam@example.com"}"""
        "listGeminiAccounts" -> """[{"name":"default","active":true,"signedIn":true,"lastUsage":{"at":$now,"quotas":[{"group":"Gemini Models","window":"Weekly Limit","remaining":88},{"group":"Gemini Models","window":"Five Hour Limit","remaining":92}]}}]"""
        "listModels" -> """[{"value":"opus","displayName":"opus","effortLevels":["low","medium","high"]},{"value":"sonnet","displayName":"sonnet"},{"value":"haiku","displayName":"haiku"}]"""
        "listRateLimits" -> """{"windows":{"five_hour":{"utilization":41}}}"""
        "workPlaces" -> """{"places":[{"name":"garden-planner","branch":"fix/uploads","path":"/home/dev/garden-planner","current":true}]}"""
        "fsList" -> """{"path":"/home/dev","parent":"/home","entries":[${
            listOf("garden-planner", "photos", "recipes", "weather-api").joinToString(",") { """{"name":"$it","kind":"dir"}""" }
        },{"name":"Queue.kt","kind":"file","size":1180},{"name":"notes.md","kind":"file","size":4210},{"name":"plan for the spring garden and the greenhouse.pdf","kind":"file","size":1840200},{"name":"seedlings.jpg","kind":"file","size":3402000}]}"""
        else -> if (op.startsWith("list")) "[]" else "null"
    }

    private val sessions = listOf(
        listOf("Garden planner", "garden-planner", 0, null), listOf("Faster search", "garden-planner", 1, "codex"),
        listOf("Weather service", "weather-api", 47, "codex"), listOf("Field notes export", "field-notes", 300, null),
        listOf("Recipe site", "recipe-site", 1500, "gemini"), listOf("Invoice reminders that go out every Monday morning", "invoices", 1600, null),
        listOf("Photo backup", "home-server", 2900, "codex"), listOf("Trip planner", "trips", 4400, null),
        listOf("Language cards", "flashcards", 5800, "gemini"), listOf("Budget import", "finance", 7300, null),
        listOf("Router logs", "home-server", 8700, "codex"), listOf("Podcast notes", "notes", 8800, null),
        listOf("Bike map", "maps", 10100, null), listOf("Backup check", "home-server", 10200, "codex"), listOf("Old drafts", "notes", 13000, null),
    ).mapIndexed { i, (title, folder, ago, engine) ->
        """{"id":"s$i","title":"$title","cwd":"/home/dev/$folder","status":"${if (i < 2) "running" else if (i == 6) "error" else "idle"}","model":"${if (engine == null) "opus" else "gpt-5.6"}","createdAt":1,"lastActivityAt":${now - (ago as Int) * MIN},"eventCount":40${if (engine != null) ""","engine":"$engine"""" else ""}}"""
    }.joinToString(",", "[", "]")

    private fun events(from: Long, vararg e: String) = e.mapIndexed { i, it -> """{"seq":${i + 1},"ts":${from + i * 20_000},"event":{$it}}""" }.joinToString(",", "[", "]")
    private fun you(text: String) = """"type":"user_message","text":"$text""""
    private fun says(text: String) = """"type":"assistant_text","text":"$text""""
    private fun uses(tool: String, key: String, value: String, id: String, agent: String? = null) =
        """"type":"tool_use","toolName":"$tool","toolUseId":"$id","input":{"$key":"$value"}${if (agent != null) ""","agent":"$agent"""" else ""}"""
    private fun gets(id: String, failed: Boolean = false) = """"type":"tool_result","toolUseId":"$id","summary":"ok","isError":$failed"""

    private val garden = events(
        now - 9 * MIN,
        you("Photos sometimes upload twice when the connection is bad. Fix it"),
        says("I'll look at the upload queue first."),
        uses("Grep", "pattern", "fun retry", "t1"), gets("t1"), uses("Read", "file_path", "src/upload/Queue.kt", "t2"), gets("t2"),
        uses("Edit", "file_path", "src/upload/Queue.kt", "t3"), gets("t3"), uses("Bash", "command", "./gradlew :app:testDebugUnitTest", "t4"), gets("t4"),
        says("**Fixed.** A retry now checks whether the first try already went through, so a photo is never sent twice.\\n\\n- **Cause:** after a timeout, the queue resent the photo even when the server had it.\\n- **Fix:** one check in `Queue.kt`, plus a test that drops the connection.\\n- **Tests:** all 24 upload tests pass."),
        """"type":"result","durationMs":184000,"turnTokens":31200,"contextTokens":61000,"contextWindow":200000""",
        you("Great. Carry on with the rest"),
        says("Next, a test on a slow connection."),
        uses("Read", "file_path", "test/upload/SlowNetwork.kt", "t5"), gets("t5"), uses("Edit", "file_path", "test/upload/SlowNetwork.kt", "t6"), gets("t6", failed = true),
        uses("Bash", "command", "./gradlew slowTest", "t7"),
    )

    private val search = events(
        now - 5 * MIN,
        you("Search takes three seconds. Why?"),
        """"type":"thinking","text":"The index may not be used."""",
        uses("Bash", "command", "explain analyze select * from notes", "q1"), gets("q1"),
        uses("Read", "file_path", "db/schema.sql", "q2", "Index survey"), gets("q2"), uses("Grep", "pattern", "create index", "q3", "Index survey"), gets("q3"),
        says("Timing each query now. The table has **no index** on the title:\\n\\n```sql\\ncreate index notes_title on notes using gin (title gin_trgm_ops);\\n```\\n\\n| Query | Before | After |\\n|---|---|---|\\n| one word | 2.9 s | 40 ms |\\n| two words | 3.4 s | 60 ms |"),
        """"type":"permission_request","requestId":"p1","toolName":"Bash","input":{"command":"psql -f db/add-index.sql"}""",
        """"type":"question_request","requestId":"p2","questions":[{"question":"Which notes should search cover?","header":"Scope","options":[{"label":"All notes","description":"Slower the first time"},{"label":"Only open ones"}]}]""",
    )

    private val feed = Json.parseToJsonElement(garden).let { all ->
        fun of(id: String, title: String, log: String) = Json.parseToJsonElement(log).let { it as kotlinx.serialization.json.JsonArray }.map { """{"sessionId":"$id","title":"$title","event":$it}""" }
        (of("s0", "Garden planner", all.toString()) + of("s1", "Faster search", search)).joinToString(",", "[", "]")
    }

    private fun task(id: String, title: String, status: String, stages: String, stage: Int, line: String) =
        """{"id":"$id","title":"$title","status":"$status","stages":[${stages.split(",").joinToString(",") { "\"$it\"" }}],"stage":$stage,"line":"$line","about":"Photos were sent twice on a bad connection.","stageNotes":{"Test":"on a slow network"},"updatedAt":$now${if (status == "done") ""","doneAt":$now""" else ""},"chatSeq":5}"""

    private val board = """{"note":"Photo uploads are fixed and in testing. Nothing on the live app has changed yet.","updatedAt":${now - MIN},"lastChange":4,"changes":[],"decisions":[{"id":"d1","title":"Send the fix to beta testers first?","detail":"About 40 people would get it a day earlier.","options":["Beta first","Everyone"],"askedAt":$now}],"tasks":[${
        listOf(
            task("uploads", "Photo uploads", "working", "Find cause,Fix,Review,Test,Live", 3, "Testing on a slow connection"),
            task("search", "Faster search", "working", "Reproduce,Find cause,Fix,Check", 1, "Timing each query"),
            task("guide", "User guide", "working", "Outline,Draft,Review,Send", 1, "Writing the watering section"),
            task("icons", "New icons", "waiting", "Draw,Check", 0, "After the guide"),
            task("sync", "Calendar sync", "waiting", "Plan,Build", 0, "After search"),
            task("map", "Plot map", "stuck", "Plan,Build", 1, "No licence for the map tiles"),
            task("login", "Sign-in page", "done", "Build,Test", 1, "Live"),
        ).joinToString(",")
    }]}"""
}
