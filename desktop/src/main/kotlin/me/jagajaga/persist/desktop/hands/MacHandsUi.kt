package me.jagajaga.persist.desktop.hands

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.jagajaga.persist.platform.Desk
import me.jagajaga.persist.ui.Button
import me.jagajaga.persist.ui.Form
import me.jagajaga.persist.ui.OutlinedButton
import me.jagajaga.persist.ui.Palette
import me.jagajaga.persist.ui.Switch
import me.jagajaga.persist.ui.Type

/** What a grant is called on its button. */
fun label(grant: Grant): String = when (grant) {
    Grant.Look -> "Always allow looking at files"
    Grant.Changes -> "Always allow changing files"
    is Grant.Program -> "Always allow ${grant.name}"
    is Grant.Input -> "Always allow typing"
    is Grant.McpServer -> "Always allow ${grant.name.take(40)}"
    Grant.Everything -> "Allow everything"
}

/** The same in a list of what a chat may do. */
fun told(grant: Grant): String? = when (grant) {
    Grant.Look -> "look at files"
    Grant.Changes -> "change files"
    is Grant.Program -> "run ${grant.name}"
    is Grant.Input -> null
    is Grant.McpServer -> "use ${grant.name}"
    Grant.Everything -> "do everything"
}

/** What the longer answers mean. */
private fun note(q: Asking): String? = when {
    Grant.Everything in q.offers -> "“Always” and “everything” count for this chat alone, until you stop it or quit the app. Everything is any command and any file."
    q.offers.isNotEmpty() -> "“Always” counts for this chat alone, until you stop it or quit the app. Keys, logins and hidden files are still asked about."
    else -> null
}

/** As tall as what it asks about, within what a screen has. */
fun askHeight(q: Asking): Int = (270 + q.detail.lines().sumOf { 1 + it.length / 60 } * 18).coerceIn(290, 560)

/** The question itself: who wants what, in full, and what can be answered. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskContent(q: Asking, more: Int, desk: Desk?, armAfterMs: Long = ARM_MS, answer: (Answer) -> Unit) {
    // It can come up under a click meant for something else: only one made after it was seen counts.
    var armed by remember(q.callId) { mutableStateOf(armAfterMs == 0L) }
    LaunchedEffect(q.callId) { if (!armed) { delay(armAfterMs); armed = true } }
    val scroll = remember(q.callId) { androidx.compose.foundation.ScrollState(0) }
    Column(Modifier.fillMaxSize().background(Palette.surface).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("“${q.title}” wants to ${q.what} on this Mac", Modifier.weight(1f), style = Type.body.copy(fontWeight = FontWeight.SemiBold))
                // Up here, always taking its place: another question arriving must not move the buttons under the mouse.
                Text(if (more > 0) "$more more waiting" else "", Modifier.widthIn(min = 100.dp), style = Type.tiny.copy(color = Palette.muted), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
            q.why?.let { Text("It says: $it", style = Type.small.copy(color = Palette.muted), maxLines = 3, overflow = TextOverflow.Ellipsis) }
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(Palette.page, Form.card).border(1.dp, Palette.border, Form.card)) {
            SelectionContainer(Modifier.fillMaxSize().verticalScroll(scroll).padding(12.dp)) {
                Text(q.detail, style = Type.small.copy(fontFamily = FontFamily.Monospace, color = Palette.text))
            }
            desk?.run { Scrollbar(scroll) }
        }
        note(q)?.let { Text(it, style = Type.tiny.copy(color = Palette.muted)) }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { answer(Answer.Yes()) }, enabled = armed,
                colors = ButtonDefaults.buttonColors(containerColor = Palette.button, contentColor = Palette.onButton),
            ) { Text("Allow once") }
            for (g in q.offers) OutlinedButton(onClick = { answer(Answer.Yes(g)) }, enabled = armed) { Text(label(g), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            OutlinedButton(onClick = { answer(Answer.No) }, enabled = armed) { Text("Don't allow") }
        }
    }
}

private const val ARM_MS = 700L

/** At the foot of the sidebar, for as long as a chat may use this Mac or is using it. */
@Composable
fun MacUseNotice(hands: MacHands) {
    val using by hands.using.collectAsState()
    if (using.isEmpty()) return
    Column(
        Modifier.padding(8.dp).fillMaxWidth().border(1.dp, Palette.border, Form.card).background(Palette.surface, Form.card).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (u in using) UsingRow(u) { hands.stopChat(u.chat) }
    }
}

@Composable
private fun UsingRow(u: UsingChat, onStop: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(u.title, style = Type.small.copy(color = Palette.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val now = u.doing.lastOrNull()
            Text(
                if (now != null) "On this Mac: $now" else "Can " + u.grants.mapNotNull(::told).let { if ("do everything" in it) listOf("do everything") else it.sorted() }.joinToString(", ").ifEmpty { "use this Mac" },
                style = Type.tiny.copy(color = if (now != null) Palette.accent else Palette.muted), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(onClick = onStop) { Text("Stop") }
    }
}

/** In Settings: whether chats may ask at all, which can now, and what was done. */
@Composable
fun MacUseSection(hands: MacHands, openLog: () -> Unit, openPrivacy: () -> Unit) {
    val on by hands.on.collectAsState()
    val using by hands.using.collectAsState()
    val unsupported by hands.unsupported.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("This Mac", style = Type.small.copy(fontWeight = FontWeight.SemiBold))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text("Let chats use this Mac", style = Type.body)
                Text("Its files, USB devices and MCP servers. Nothing happens until you allow it: a chat has to ask you here first.", style = Type.tiny)
            }
            Switch(on) { hands.turn(it) }
        }
        if (on && unsupported) Text("Your server is too old for this. Update Claude Persist there.", style = Type.tiny.copy(color = Palette.error))
        for (u in using) UsingRow(u) { hands.stopChat(u.chat) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = openLog) { Text("Show what was done") }
            OutlinedButton(onClick = openPrivacy) { Text("Full Disk Access…") }
            Spacer(Modifier)
        }
    }
}
