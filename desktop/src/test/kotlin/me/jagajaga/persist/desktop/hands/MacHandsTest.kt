package me.jagajaga.persist.desktop.hands

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class MacHandsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val home by lazy { tmp.newFolder("home") }
    private val log by lazy { File(home, "log/mac-use.log") }

    private class FakeLine : Line {
        override val connected = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
        override val pushes = MutableSharedFlow<JsonObject>(extraBufferCapacity = 64)
        val sent = CopyOnWriteArrayList<Pair<String, Map<String, JsonElement>>>()
        @Volatile var open: List<String> = emptyList()
        @Volatile var failing = 0
        override suspend fun request(op: String, params: Map<String, JsonElement>, waitMs: Long): JsonElement {
            if (op == "macResult" && failing-- > 0) throw java.io.IOException("dropped")
            sent += op to params
            return if (op == "macHello") JsonObject(mapOf("calls" to JsonArray(open.map(::JsonPrimitive)))) else JsonNull
        }
        override suspend fun upload(chat: String, file: File, onProgress: (Long) -> Unit) = "/srv/$chat/${file.name}"
        override suspend fun download(serverPath: String, target: File, onProgress: (Long, Long) -> Unit) { target.parentFile.mkdirs(); target.writeText("from $serverPath") }
        fun result(id: String) = sent.firstOrNull { it.first == "macResult" && it.second["callId"] == JsonPrimitive(id) }?.second
        fun text(id: String) = (result(id)?.get("text") as? JsonPrimitive)?.content
    }

    private val line = FakeLine()
    private val hands by lazy {
        MacHands(scope, line, home, log, File(home, "cache").also { it.mkdirs() }, "MacBook", "macOS 26", "1.4.0", true, {}).also { it.start() }
    }

    @After fun end() { hands.close(); scope.cancel() }

    private fun <T : Any> until(what: String, get: () -> T?): T {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) { get()?.let { return it }; Thread.sleep(20) }
        throw AssertionError("timed out: $what; sent ${line.sent}")
    }

    private fun push(id: String, tool: String, args: String, chat: String = "s1") {
        hands
        line.pushes.tryEmit(Json.parseToJsonElement("""{"kind":"mac_call","callId":"$id","sessionId":"$chat","title":"Chat $chat","tool":"$tool","args":$args}""") as JsonObject)
    }
    private fun ask(id: String) = until("question $id") { hands.asking.value.firstOrNull { it.callId == id } }
    private fun said(id: String) = until("result $id") { line.text(id) }

    @Test
    fun `nothing runs before the owner answers, and no means no`() {
        push("c1", "run", """{"command":"touch made","why":"to test"}""")
        val q = ask("c1")
        assertEquals("touch made", q.detail)
        assertEquals("to test", q.why)
        Thread.sleep(200)
        assertFalse(File(home, "made").exists())
        hands.answer("c1", Answer.No)
        assertEquals("The owner said no on the Mac.", said("c1"))
        assertFalse(File(home, "made").exists())
        assertTrue(log.readText().contains("refused: run a command: touch made"))
    }

    @Test
    fun `a command runs once allowed, in the home folder, and its exit code is told`() {
        push("c1", "run", """{"command":"pwd; echo oops >&2; exit 3","why":""}""")
        ask("c1"); hands.answer("c1", Answer.Yes())
        val text = said("c1")
        assertTrue(text, text.startsWith("Exit code 3."))
        assertTrue(text, home.canonicalPath in text && "oops" in text)
        assertEquals(JsonPrimitive(true), line.result("c1")!!["isError"])
        push("c2", "run", """{"command":"pwd","why":""}""")
        ask("c2")
    }

    @Test
    fun `an answer for good covers the next one and the questions already waiting, in that chat`() {
        File(home, "a.txt").writeText("hello")
        push("c1", "read", """{"path":"~/a.txt"}""")
        push("c2", "read", """{"path":"a.txt"}""")
        push("x1", "read", """{"path":"a.txt"}""", chat = "s2")
        ask("c1"); ask("c2"); ask("x1")
        hands.answer("c1", Answer.Yes(Grant.Look))
        assertEquals("1\thello\n", said("c1"))
        assertEquals("1\thello\n", said("c2"))
        assertEquals(listOf("x1"), until("others gone") { hands.asking.value.map { it.callId }.takeIf { it.size == 1 } })
    }

    @Test
    fun `a grant that was not offered is not given`() {
        File(home, ".ssh").mkdirs(); File(home, ".ssh/id").writeText("key")
        push("c1", "read", """{"path":"~/.ssh/id"}""")
        assertEquals(emptyList<Grant>(), ask("c1").offers)
        hands.answer("c1", Answer.Yes(Grant.Everything))
        said("c1")
        push("c2", "read", """{"path":"~/.ssh/id"}""")
        ask("c2")
    }

    @Test
    fun `stop ends the command and everything it started, and takes the permission back`() {
        push("c1", "run", """{"command":"sleep 300 & echo ${'$'}! > pid; sleep 300","why":""}""")
        ask("c1"); hands.answer("c1", Answer.Yes(Grant.Everything))
        val pid = until("pid") { File(home, "pid").takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() }
        assertTrue(ProcessHandle.of(pid).isPresent)
        assertEquals("sleep 300 & echo ${'$'}! > pid; sleep 300", until("shown") { hands.using.value.firstOrNull()?.doing?.firstOrNull() })
        hands.stopAll()
        assertTrue(said("c1").startsWith("Stopped"))
        assertFalse("the child is gone", ProcessHandle.of(pid).map { it.isAlive }.orElse(false))
        push("c2", "run", """{"command":"true","why":""}""")
        ask("c2")
    }

    @Test
    fun `the same call sent again after a reconnect is done once, and its lost answer sent again`() {
        line.failing = 1
        push("c1", "run", """{"command":"echo x >> count","why":""}""")
        ask("c1"); hands.answer("c1", Answer.Yes())
        push("c1", "run", """{"command":"echo x >> count","why":""}""")
        said("c1")
        push("c1", "run", """{"command":"echo x >> count","why":""}""")
        Thread.sleep(300)
        assertEquals(listOf("x"), File(home, "count").readLines())
        assertTrue(hands.asking.value.isEmpty())
    }

    @Test
    fun `on reconnect, what the server has forgotten is ended`() {
        push("c1", "run", """{"command":"sleep 300","why":""}""")
        push("c2", "run", """{"command":"sleep 300","why":""}""")
        for (id in listOf("c1", "c2")) { ask(id); hands.answer(id, Answer.Yes()) }
        until("both run") { hands.using.value.firstOrNull()?.doing?.takeIf { it.size == 2 } }
        line.open = listOf("c2")
        line.connected.tryEmit(Unit)
        assertTrue(said("c1").startsWith("Stopped"))
        assertEquals(null, line.text("c2"))
    }

    @Test
    fun `switched off, calls are not even looked at`() = runBlocking {
        hands.turn(false)
        push("c1", "devices", "{}")
        Thread.sleep(300)
        assertTrue(hands.asking.value.isEmpty())
        until("goodbye") { line.sent.firstOrNull { it.first == "macBye" } }
        Unit
    }

    @Test
    fun `a console is talked to while it runs`() {
        push("c1", "run", """{"command":"while read l; do echo got ${'$'}l; [ ${'$'}l = end ] && break; done","why":"","input":true}""")
        ask("c1"); hands.answer("c1", Answer.Yes())
        until("running") { hands.using.value.firstOrNull()?.doing?.firstOrNull() }
        Thread.sleep(500)
        push("c2", "send", """{"id":"c1","text":"hello\n"}""")
        assertEquals("hello\n\ninto: while read l; do echo got ${'$'}l; [ ${'$'}l = end ] && break; done", ask("c2").detail)
        hands.answer("c2", Answer.Yes(Grant.Input("c1")))
        said("c2")
        push("x", "send", """{"id":"c1","text":"end\n"}""", chat = "s2")
        assertTrue(said("x").startsWith("No command with that id"))
        push("c3", "send", """{"id":"c1","text":"end\n"}""")
        assertTrue(said("c1"), "got hello\ngot end" in said("c1"))
    }

    @Test
    fun `files - write, edit, search and copy`() {
        push("w", "write", """{"path":"~/Documents/n.txt","content":"one two"}""")
        assertTrue(ask("w").detail.endsWith("/Documents/n.txt\n\none two"))
        hands.answer("w", Answer.Yes(Grant.Changes)); said("w")
        push("e", "edit", """{"path":"~/Documents/n.txt","old_text":"two","new_text":"три"}""")
        said("e")
        assertEquals("one три", File(home, "Documents/n.txt").readText())
        push("e2", "edit", """{"path":"~/Documents/n.txt","old_text":"zero","new_text":"x"}""")
        assertTrue(said("e2").startsWith("That text is not in"))
        File(home, ".secret").mkdirs(); File(home, ".secret/n.txt").writeText("три")
        push("s", "search", """{"path":"~","name":"*.TXT","text":"три"}""")
        ask("s"); hands.answer("s", Answer.Yes(Grant.Look))
        assertTrue(said("s"), "Documents/n.txt:1: one три" in said("s") && ".secret/n.txt" !in said("s"))
        push("up", "copy_to_server", """{"path":"~/Documents/n.txt"}""")
        assertEquals("Copied to /srv/s1/n.txt on the server.", said("up"))
        push("down", "copy_to_mac", """{"server_path":"/srv/fw.bin","path":"~/Downloads/fw.bin"}""")
        said("down")
        assertEquals("from /srv/fw.bin", File(home, "Downloads/fw.bin").readText())
    }

    @Test
    fun `an MCP server set up on the Mac is started once and used`() {
        val server = File(home, "server.sh").apply {
            writeText(
                """
                echo started >> "${home.path}/starts"
                while IFS= read -r l; do
                  id=${'$'}(printf %s "${'$'}l" | sed -n 's/.*"id":\([0-9]*\).*/\1/p')
                  case "${'$'}l" in
                    *'"initialize"'*) echo '{"jsonrpc":"2.0","method":"notifications/x"}'; echo "{\"jsonrpc\":\"2.0\",\"id\":${'$'}id,\"result\":{}}";;
                    *'"tools/list"'*) echo "{\"jsonrpc\":\"2.0\",\"id\":${'$'}id,\"result\":{\"tools\":[{\"name\":\"read_dtc\",\"description\":\"Fault codes\",\"inputSchema\":{\"type\":\"object\"}}]}}";;
                    *'"tools/call"'*) echo "{\"jsonrpc\":\"2.0\",\"id\":${'$'}id,\"result\":{\"content\":[{\"type\":\"text\",\"text\":\"P0420 ${'$'}KEY\"}]}}";;
                  esac
                done
                """.trimIndent(),
            )
        }
        File(home, ".cursor").mkdirs()
        File(home, ".cursor/mcp.json").writeText("""{"mcpServers":{"rr":{"command":"sh","args":["${server.path}"],"env":{"KEY":"k1"}}}}""")
        push("l", "mcp_tools", "{}")
        ask("l"); hands.answer("l", Answer.Yes())
        assertTrue(said("l"), "- rr (set up in Cursor)" in said("l"))
        assertFalse("names only, no secrets", "k1" in said("l"))
        push("t", "mcp_tools", """{"server":"rr"}""")
        assertFalse(File(home, "starts").exists())
        ask("t"); hands.answer("t", Answer.Yes(Grant.McpServer("rr")))
        assertTrue(said("t"), "read_dtc: Fault codes" in said("t"))
        push("c", "mcp_call", """{"server":"rr","tool":"read_dtc","arguments":{"module":"engine"}}""")
        assertEquals("P0420 k1", said("c"))
        assertEquals(listOf("started"), File(home, "starts").readLines())
        push("n", "mcp_call", """{"server":"nope","tool":"x"}""")
        ask("n"); hands.answer("n", Answer.Yes())
        assertTrue(said("n").startsWith("No MCP server \"nope\""))
    }

    @Test
    fun `long output keeps its beginning and end`() {
        val c = Captured(5, 5)
        "0123456789abcdef".forEach { c.add(it.toString()) }
        assertEquals("01234\n… 6 characters left out …\nbcdef", c.text())
    }

    @Test
    fun `USB devices are found in both of macOS's shapes, the Mac's own buses left out`() {
        val old = """{"SPUSBDataType":[{"_name":"USB31Bus","host_controller":"x","_items":[{"_name":"Hub","product_id":"0x1","vendor_id":"0x2","_items":[{"_name":"FT232R","manufacturer":"FTDI","product_id":"0x6001","vendor_id":"0x0403","serial_num":"A1"}]}]}]}"""
        assertEquals(2, MacDevices.usb(old).size)
        assertTrue(MacDevices.usb(old)[1], "FT232R" in MacDevices.usb(old)[1] && "0x6001" in MacDevices.usb(old)[1])
        val bus = """{"SPUSBHostDataType":[{"_name":"USB 3.0 Bus","Driver":"x","USBControllerKeyPCIDeviceID":"0x1100","USBControllerKeyPCIVendorID":"0x1b73","USBKeyLocationID":"0x02000000","_items":[{"_name":"Pixel","USBDeviceKeyProductID":"0x4ee7","USBDeviceKeyVendorID":"0x18d1"}]}]}"""
        assertEquals(1, MacDevices.usb(bus).size)
        assertTrue(MacDevices.usb(bus)[0].startsWith("Pixel, "))
    }
}
