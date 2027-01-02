package me.jagajaga.persist.ui

import me.jagajaga.persist.SourceTree
import me.jagajaga.persist.data.*
import me.jagajaga.persist.ui.chat.Engines
import me.jagajaga.persist.ui.chat.Joined
import me.jagajaga.persist.ui.chat.ThreadItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LookTest {
    private val wasDesktop = Form.desktop
    @Before fun phone() { Form.desktop = false }
    @After fun reset() { Form.desktop = wasDesktop }

    @Test
    fun `steps of one agent in a row are one card, and words or another agent end it`() {
        fun step(key: String, agent: String? = null) = ThreadItem.Thinking(key, "…", agent)
        val a = step("a"); val b = step("b"); val other = step("c", "survey")
        assertEquals(Joined(before = false, after = true), Joined.of(null, a, b))
        assertEquals(Joined(before = true, after = false), Joined.of(a, b, other))
        assertEquals(Joined.Alone, Joined.of(b, other, null))
        Form.desktop = true
        assertEquals("a Mac groups them too", Joined(before = true, after = true), Joined.of(a, b, a))
    }

    @Test
    fun `every account says what is used, though Gemini counts what is left`() {
        val lines = AccountLines.of(
            listOf(AccountInfo("work", "/w", active = true, lastUsage = AccountUsage(mapOf("five_hour" to RateWindow(utilization = 51.0), "seven_day" to RateWindow(utilization = 41.0)))), AccountInfo("home", "/h")),
            listOf(CodexAccountInfo("default", signedIn = true, email = "sam@example.com")),
            listOf(GeminiAccountInfo("g", "/g", signedIn = true, lastUsage = GeminiAccountUsage(quotas = listOf(GeminiQuota("Gemini Models", "Weekly Limit", 88.0), GeminiQuota("Gemini Models", "Five Hour Limit", 92.0))))),
        )
        assertEquals(listOf("5h" to 51, "7d" to 41), lines[0].windows)
        assertEquals(listOf(true, false, false, false), lines.map { it.active })
        assertEquals("sam", lines[2].name)
        assertEquals(Engines.GEMINI to listOf("5h" to 8, "7d" to 12), lines[3].engine to lines[3].windows)
    }

    @Test
    fun `chats with a question come newest question first, and only those on the list`() {
        val chats = listOf("a", "b", "c").map { SessionInfo(it, it, "/") }
        val heads = listOf(ChatHead("a", ask = "first?", askedAt = 1), ChatHead("b", line = "Testing"), ChatHead("c", ask = "second?", askedAt = 2), ChatHead("gone", ask = "?", askedAt = 3))
        assertEquals(listOf("c", "a"), ChatHead.asking(heads.associateBy { it.sessionId }, chats).map { it.first.id })
    }

    /** One engine, one mark: a second place choosing its own colour or shape for Claude would drift from the first. */
    private val ownMark = Regex("""tones\.claude|Icons\.\w+\.(Emergency|Asterisk)|\bengineLook\(""")

    @Test
    fun `an engine's mark is drawn in one place`() {
        val offenders = SourceTree.kotlin.filter { it.name !in setOf("Look.kt", "Theme.kt") }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line -> if (ownMark.containsMatchIn(line)) "${f.name}:${i + 1}: ${line.trim()}" else null }
        }
        assertEquals("use EngineMark or ChatMark", emptyList<String>(), offenders)
        assertTrue(ownMark.containsMatchIn(SourceTree.find("ui/Look.kt").readText()))
    }

    /** Groups of rows have one shape, from Look.kt, in either look. */
    private val ownRows = Regex("""\bgroupShape\(|\bGROUP_GAP\b""")

    @Test
    fun `a group of rows is shaped in one place`() {
        val offenders = SourceTree.kotlin.filter { it.name !in setOf("Look.kt", "Controls.kt") }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line -> if (ownRows.containsMatchIn(line)) "${f.name}:${i + 1}: ${line.trim()}" else null }
        }
        assertEquals("use groupRow or Group", emptyList<String>(), offenders)
    }
}
