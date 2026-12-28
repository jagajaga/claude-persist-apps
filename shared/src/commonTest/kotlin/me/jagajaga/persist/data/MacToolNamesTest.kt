package me.jagajaga.persist.data

import kotlinx.serialization.json.Json
import me.jagajaga.persist.ui.chat.ThreadModel
import org.junit.Assert.assertEquals
import org.junit.Test

class MacToolNamesTest {
    @Test
    fun `a Mac tool's card says Mac, what it does and with what, on every engine`() {
        for (n in listOf("mcp__mac__copy_to_server", "mcp_mac_copy_to_server")) assertEquals("Mac: copy to server", ToolNames.shown(n))
        for (n in listOf("Bash", "mcp__macro__run", "mcp__taskboard__update")) assertEquals(n, ToolNames.shown(n))
        assertEquals("adb devices", ThreadModel.toolLabel("mcp__mac__run", Json.parseToJsonElement("""{"why":"to see phones","command":"adb devices"}""")))
    }
}
