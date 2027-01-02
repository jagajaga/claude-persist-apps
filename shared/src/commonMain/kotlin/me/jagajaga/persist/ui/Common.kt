package me.jagajaga.persist.ui

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import me.jagajaga.persist.net.ConnectionState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What the connection is doing, said plainly, whenever it is not simply up.
 *
 * On a bad network the honest answer is the useful one: "reconnecting in 4s,
 * 2 messages queued" tells you your words are safe and when to look again;
 * a spinner tells you nothing.
 */
@Composable
fun ConnectionBanner(
    state: ConnectionState,
    queued: Int,
    onLogin: () -> Unit,
    onRetry: () -> Unit,
    sending: me.jagajaga.persist.data.Store.SendStatus = me.jagajaga.persist.data.Store.SendStatus(),
    onSendNow: () -> Unit = {},
) {
    if (state is ConnectionState.Online && queued == 0) return
    // Reconnecting on opening the app takes about a second: not worth a
    // banner flashing up every time. Shown if it takes longer.
    var patient by remember { mutableStateOf(state !is ConnectionState.Connecting) }
    LaunchedEffect(state is ConnectionState.Connecting) {
        if (state is ConnectionState.Connecting) {
            delay(2_000)
        }
        patient = true
    }
    if (!patient && queued == 0) return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val queuedText = if (queued > 0) " · $queued queued" else ""
    val (text, color, action) = when (state) {
        // Online with messages waiting: say what the last try ran into, and offer to try now.
        // The live link still works but the sign-in behind it has gone (a
        // pasted picture uploads over plain HTTP): say so, and offer the fix.
        is ConnectionState.Online -> if (sending.signedOut) {
            Triple("Signed out · $queued waiting to send. Sign in again to send ${if (queued == 1) "it" else "them"}.", Palette.warnSoft, "Sign in" to onLogin)
        } else {
            val last = when {
                sending.trying -> "sending now"
                sending.lastTryAt == 0L -> "waiting"
                else -> "last try ${((now - sending.lastTryAt) / 1000).coerceAtLeast(0)}s ago" + (sending.lastError?.let { ": $it" } ?: "")
            }
            Triple("$queued queued · $last", if (sending.lastError != null) Palette.warnSoft else Palette.accentSoft, "Send now" to onSendNow)
        }
        is ConnectionState.Connecting -> Triple("Connecting…$queuedText", Palette.accentSoft, null)
        is ConnectionState.Offline -> {
            val secs = ((state.retryAtMs - now) / 1000).coerceAtLeast(0)
            Triple("Offline — retrying in ${secs}s$queuedText", Palette.warnSoft, "Retry now" to onRetry)
        }
        is ConnectionState.NeedsLogin -> Triple("Login expired$queuedText", Palette.errorSoft, "Log in" to onLogin)
    }
    Row(
        (if (Form.desktop) Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth().background(color, RoundedCornerShape(10.dp)) else Modifier.padding(start = PHONE_EDGE, end = PHONE_EDGE, bottom = 8.dp).fillMaxWidth().background(color, Form.card))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text, style = Type.small.copy(color = Palette.text), maxLines = 3, modifier = Modifier.weight(1f, fill = false))
        if (action != null) {
            Text(
                action.first,
                style = Type.small.copy(color = Palette.accent, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.clickable { action.second() }.padding(start = 12.dp),
            )
        }
    }
}

/** A word marking what kind of thing something is: "orphan" on a process, "Gemini" or "Codex" on a chat. */
@Composable
fun Badge(text: String, color: Color) {
    Text(
        text,
        style = Type.tiny.copy(color = color, fontWeight = FontWeight.Medium),
        modifier = (if (Form.desktop) Modifier.background(color.copy(alpha = 0.13f), RoundedCornerShape(50)) else Modifier.border(1.dp, color, RoundedCornerShape(4.dp))).padding(horizontal = if (Form.desktop) 7.dp else 5.dp, vertical = 1.dp),
    )
}

/** One of a few choices: filled when on. */
@Composable
fun Toggle(text: String, on: Boolean, onClick: () -> Unit) {
    val shape = if (Form.desktop) RoundedCornerShape(50) else RoundedCornerShape(if (on && !Form.oneUi) 12.dp else 18.dp)
    val off = if (Form.desktop) Palette.raised else if (Form.oneUi) Color.Transparent else Palette.raised
    val fill = if (Form.oneUi) Palette.text else Palette.button
    Box(
        Modifier
            .then(if (Form.desktop) Modifier else Modifier.height(36.dp))
            .clip(shape)
            .background(if (on) fill else off)
            .clickable(onClick = onClick)
            .semantics { selected = on }
            .padding(horizontal = if (Form.desktop) 12.dp else 14.dp, vertical = if (Form.desktop) 5.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = (if (Form.desktop) Type.small else Type.body.copy(fontSize = 14.sp))
                .copy(color = if (!on) Palette.muted else if (Form.oneUi) Palette.page else Palette.onButton, fontWeight = if (Form.desktop) FontWeight.Medium else FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}

/** Green when idle and done, pulsing blue while working, red on error. */
@Composable
fun StatusDot(working: Boolean, error: Boolean = false, modifier: Modifier = Modifier) {
    val color = when {
        error -> Palette.error
        working -> Palette.accent
        else -> Palette.ok
    }
    if (working) {
        DisposableEffect(Unit) {
            Pulse.users.intValue++
            onDispose { Pulse.users.intValue-- }
        }
    }
    Box(
        modifier
            .size(9.dp)
            // Read while drawing, not composing: a step redraws the dot, nothing else.
            .graphicsLayer { alpha = if (working) Pulse.alpha.floatValue else 1f }
            .background(color, CircleShape),
    )
}

/** macOS's sign of something under way: spokes, the darkest going round in steps. */
@Composable
fun Spinner(color: Color = Palette.muted, size: androidx.compose.ui.unit.Dp = 15.dp, modifier: Modifier = Modifier) {
    DisposableEffect(Unit) {
        Pulse.users.intValue++
        Pulse.spinners.intValue++
        onDispose { Pulse.users.intValue--; Pulse.spinners.intValue-- }
    }
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        val turn = Pulse.turn.intValue
        val r = this.size.minDimension / 2
        for (k in 0 until 12) {
            val behind = (turn - k + 12) % 12
            val a = k * Math.PI / 6
            val way = androidx.compose.ui.geometry.Offset(kotlin.math.sin(a).toFloat(), -kotlin.math.cos(a).toFloat())
            drawLine(color, center + way * (r * 0.52f), center + way * (r * 0.92f), strokeWidth = r * 0.2f, cap = androidx.compose.ui.graphics.StrokeCap.Round, alpha = (1f - behind * 0.085f).coerceAtLeast(0.14f))
        }
    }
}

/**
 * One pulse for every working dot, in a few steps a second.
 *
 * Each dot ran its own smooth animation, and a smooth animation redraws the
 * screen at the display's rate -- 60 to 120 times a second for as long as
 * anything worked, which with agents running was all the time the app was
 * open. Stepped and shared, the screen changes about three times a second,
 * and not at all while nothing works.
 */
object Pulse {
    val users = androidx.compose.runtime.mutableIntStateOf(0)
    val spinners = androidx.compose.runtime.mutableIntStateOf(0)
    val alpha = androidx.compose.runtime.mutableFloatStateOf(1f)
    private val steps = floatArrayOf(1f, 0.78f, 0.55f, 0.4f, 0.55f, 0.78f)
    private const val STEP_MS = 300L
    /** How many twelfths round a desktop's spinner has gone; a phone has none, and nothing steps for it there. */
    val turn = androidx.compose.runtime.mutableIntStateOf(0)
    private const val TURN_MS = 100L

    /** Runs where the app is composed; still while no dot is working. */
    @Composable
    fun Driver() {
        LaunchedEffect(Unit) {
            androidx.compose.runtime.snapshotFlow { users.intValue > 0 }.collectLatest { active ->
                if (!active) {
                    alpha.floatValue = 1f
                    return@collectLatest
                }
                var i = 0
                while (true) {
                    alpha.floatValue = steps[i]
                    i = (i + 1) % steps.size
                    if (spinners.intValue == 0) delay(STEP_MS)
                    else repeat((STEP_MS / TURN_MS).toInt()) { turn.intValue = (turn.intValue + 1) % 12; delay(TURN_MS) }
                }
            }
        }
    }
}

private val clockFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
private val dayFormat = SimpleDateFormat("d MMM", Locale.getDefault())

fun clock(ms: Long): String = clockFormat.format(Date(ms))

/** "now", "5m", "3h", "yesterday", "12 Oct" -- for lists, where space is short. */
fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
    if (ms <= 0) return ""
    val minutes = (now - ms) / 60_000
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        minutes < 24 * 60 -> "${minutes / 60}h"
        // Short enough to leave a phone's row to the chat's name.
        !Form.desktop && minutes < 7 * 24 * 60 -> "${minutes / (24 * 60)}d"
        minutes < 48 * 60 -> "yesterday"
        else -> dayFormat.format(Date(ms))
    }
}

fun bytes(n: Long): String = when {
    n >= 1L shl 40 -> String.format(Locale.ROOT, "%.1f TB", n / (1L shl 40).toDouble())
    n >= 1L shl 30 -> String.format(Locale.ROOT, "%.1f GB", n / (1L shl 30).toDouble())
    n >= 1L shl 20 -> String.format(Locale.ROOT, "%.1f MB", n / (1L shl 20).toDouble())
    n >= 1L shl 10 -> String.format(Locale.ROOT, "%.0f KB", n / (1L shl 10).toDouble())
    else -> "$n B"
}
