package me.jagajaga.persist

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import me.jagajaga.persist.data.SessionInfo
import me.jagajaga.persist.ui.ChatRow
import me.jagajaga.persist.ui.Form
import me.jagajaga.persist.ui.Look
import me.jagajaga.persist.ui.PersistTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test

class EngineBadgeTest {
    @get:Rule val compose = createComposeRule()
    @After fun reset() { Form.look = Look.Expressive }

    @Test fun longTitlesLeaveRoomForEveryEngineBadgeInBothLooks() {
        val labels = listOf("Claude", "Codex", "Gemini")
        compose.setContent {
            PersistTheme {
                Column {
                    for ((index, label) in labels.withIndex()) ChatRow(
                        SessionInfo("chat-$index", "Release $index review and deployment checklist for the next update", "/", engine = label.lowercase()),
                        detail = "release", progress = null, unread = false, onMenu = {}, modifier = Modifier,
                    ) {}
                }
            }
        }
        for (look in Look.entries) {
            compose.runOnIdle { Form.look = look }
            labels.forEach { compose.onNodeWithContentDescription(it, useUnmergedTree = true).assertIsDisplayed() }
        }
    }
}
