package me.jagajaga.persist.desktop.hands

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CodexMcpTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun config(text: String) = McpConfig(tmp.root).also { File(tmp.root, ".codex").mkdirs(); File(tmp.root, ".codex/config.toml").writeText(text) }

    @Test
    fun `reads what codex mcp add writes, and every field codex takes`() {
        val s = config(
            """
            model = "gpt-6.3" # as Codex leaves it

            [mcp_servers.rr]
            command = "/Applications/RR Diagnostics.app/Contents/Helpers/rr-mcp"
            args = ["--offline"]

            [mcp_servers.rr.env]
            KEY = "k1"

            [mcp_servers."has.dot"]
            command = "x"

            [mcp_servers.full]
            command = "x"
            cwd = "~/w"
            env_vars = ["A", { name = "B", source = "local" }, { name = "C", source = "remote" }]
            enabled_tools = ["a", "b"]
            disabled_tools = ["b"]

            [mcp_servers.web]
            url = "http://127.0.0.1:1/mcp"
            bearer_token_env_var = "TOKEN"
            http_headers = { X-One = "1" }
            env_http_headers = { X-Two = "TWO" }

            [mcp_servers.off]
            command = "x"
            enabled = false

            [projects."/Users/me/w"]
            trust_level = "trusted"
            """.trimIndent(),
        ).servers().associateBy { it.name }
        assertEquals(setOf("rr", "has.dot", "full", "web"), s.keys)
        assertEquals(McpEntry("rr", "Codex", "/Applications/RR Diagnostics.app/Contents/Helpers/rr-mcp", listOf("--offline"), mapOf("KEY" to "k1")), s["rr"])
        val full = s.getValue("full")
        assertEquals("~/w" to listOf("A", "B"), full.folder to full.shellEnv)
        assertEquals(listOf(true, false, false), listOf("a", "b", "c").map(full::offers))
        val web = s.getValue("web").withShell { mapOf("TOKEN" to "t", "TWO" to "2") }
        assertEquals(mapOf("X-One" to "1", "X-Two" to "2", "Authorization" to "Bearer t"), web.headers)
        val e = assertThrows(Refusal::class.java) { s.getValue("web").withShell { emptyMap() } }
        assertTrue(e.message, "TOKEN" in e.message!!)
    }

    @Test
    fun `a missing or broken file is no servers, and the others are still found`() {
        assertEquals(emptyList<McpEntry>(), McpConfig(tmp.root).servers())
        val c = config("[mcp_servers.rr\ncommand = ")
        File(tmp.root, ".cursor").mkdirs()
        File(tmp.root, ".cursor/mcp.json").writeText("""{"mcpServers":{"rr":{"command":"y"}}}""")
        assertEquals(listOf("Cursor"), c.servers().map { it.from })
    }

    @Test
    fun `a tool switched off in Codex is neither shown nor called`() {
        val called = ArrayList<String>()
        val link = object : McpLink {
            override val alive = true
            override fun close() = Unit
            override fun request(method: String, params: JsonObject, stopped: () -> Boolean): JsonObject {
                called += method
                return JsonObject(mapOf("tools" to JsonArray(listOf("read", "flash").map { JsonObject(mapOf("name" to JsonPrimitive(it))) })))
            }
        }
        val mcp = LocalMcp(config("[mcp_servers.rr]\ncommand = \"x\"\ndisabled_tools = [\"flash\"]")) { link }
        val shown = mcp.tools("rr").text
        assertTrue(shown, "- read" in shown && "flash" !in shown)
        assertThrows(Refusal::class.java) { mcp.call("rr", "flash", JsonObject(emptyMap())) { false } }
        assertFalse("tools/call" in called)
        mcp.call("rr", "read", JsonObject(emptyMap())) { false }
        assertTrue("tools/call" in called)
    }

    @Test
    fun `the shell's own variables are found, whatever it prints when it starts`() {
        val sh = File(tmp.root, "sh").apply { writeText("#!/bin/sh\necho Welcome\nexport MY_TOKEN='a=b\nc'\neval \"\$2\"\n"); setExecutable(true) }
        assertEquals("a=b\nc", shellVariables(listOf(sh.path, "-ilc"))["MY_TOKEN"])
        assertTrue(shellVariables().containsKey("PATH"))
        assertTrue(shellVariables(listOf("/nope")).containsKey("PATH"))
    }
}
