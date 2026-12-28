package me.jagajaga.persist.desktop.hands

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.jagajaga.persist.ui.PersistTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AskContentTest {
    @get:Rule val rule = createComposeRule()
    private var more by mutableStateOf(0)
    private var question by mutableStateOf(ask("c1", "adb devices"))
    private val said = ArrayList<Answer>()

    private fun ask(id: String, command: String) = Asking(id, "s", "rr|L322", "run a command", command, "to test", listOf(Grant.Program("adb"), Grant.Everything))

    @Before fun desktop() { me.jagajaga.persist.ui.Form.desktop = true }

    private fun show(width: Int) = rule.setContent {
        PersistTheme { Box(Modifier.size(width.dp, 300.dp)) { AskContent(question, more, null) { said += it } } }
    }

    private fun buttons() = listOf("Allow once", "Always allow adb", "Allow everything", "Don't allow").map { rule.onNodeWithText(it).getUnclippedBoundsInRoot() }

    private fun stay(width: Int) {
        rule.mainClock.autoAdvance = false
        show(width)
        rule.mainClock.advanceTimeBy(1000)
        val before = buttons()
        assertTrue("$before", before.all { it.right <= width.dp && it.bottom <= 300.dp })
        more = 3
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("3 more waiting").assertExists()
        assertEquals("another question must not move the buttons", before, buttons())
    }

    @Test fun `the buttons stay where they are when another question comes, at the window's own width`() = stay(580)
    @Test fun `and at its narrowest`() = stay(440)

    @Test
    fun `a click meant for something else answers nothing, for the next question too`() {
        rule.mainClock.autoAdvance = false
        show(580)
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Allow once").assertIsNotEnabled()
        rule.mainClock.advanceTimeBy(700)
        rule.onNodeWithText("Allow once").assertIsEnabled().performClick()
        assertEquals(listOf<Answer>(Answer.Yes()), said)
        question = ask("c2", "rm -rf x")
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("Allow once").assertIsNotEnabled()
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("Don't allow").performClick()
        assertEquals(Answer.No, said.last())
    }
}
