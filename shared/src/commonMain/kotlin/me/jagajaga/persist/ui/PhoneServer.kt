package me.jagajaga.persist.ui

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.jagajaga.persist.data.AccountInfo
import me.jagajaga.persist.data.CodexAccountInfo
import me.jagajaga.persist.data.GeminiAccountInfo
import me.jagajaga.persist.data.ServerStats
import me.jagajaga.persist.data.Store
import me.jagajaga.persist.data.UsageSnapshot
import me.jagajaga.persist.ui.chat.Engines
import java.util.Locale
import kotlin.math.roundToInt

/** The server at a glance on a phone: four tiles, two by two. */
@Composable
internal fun ServerTiles(s: ServerStats) {
    val used = s.memory.totalBytes - s.memory.availableBytes
    val load = String.format(Locale.ROOT, "%.1f", s.load.firstOrNull() ?: 0.0)
    val tones = Palette.tones
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tile(tones.gemini, Scallop.Cookie, Icons.Rounded.Memory, s.cpuPercent?.let { String.format(Locale.ROOT, "%.0f%%", it) } ?: "…", "CPU · load $load", Modifier.weight(1f), s.cpuPercent?.let { (it / 100).toFloat() } ?: 0f)
            Tile(tones.violet, Scallop.Flower, Icons.Rounded.DeveloperBoard, bytes(used), "of ${bytes(s.memory.totalBytes)} RAM", Modifier.weight(1f), part(used, s.memory.totalBytes))
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tile(tones.codex, Scallop.Clover, Icons.Rounded.Bolt, s.tokens?.let { compactCount(it.lastMinute.processed) } ?: "…", "tokens a minute", Modifier.weight(1f))
            Tile(tones.sand, Scallop.Gem, Icons.Rounded.SwapVert, s.network?.let { "↓${rate(it.rxBytesPerSec)} ↑${rate(it.txBytesPerSec)}" } ?: "…", "network", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Tile(tone: Tone, shape: Shape, icon: ImageVector, value: String, label: String, modifier: Modifier, full: Float? = null) {
    // Half a screen wide whatever the text size: very large text would leave nothing of the number.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.1f))) { TileContent(tone, shape, icon, value, label, modifier, full) }
}

@Composable
private fun TileContent(tone: Tone, shape: Shape, icon: ImageVector, value: String, label: String, modifier: Modifier, full: Float?) {
    if (Form.oneUi) {
        Column(modifier.fillMaxHeight().clip(Form.card).background(Palette.surface).padding(horizontal = 13.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShapeMark(shape, tone, 34.dp) { Icon(icon, contentDescription = null, tint = tone.on, modifier = Modifier.size(20.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(value, style = Type.title.copy(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(label, style = Type.small.copy(fontSize = 12.sp, lineHeight = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            full?.let { UseBar(it) }
        }
        return
    }
    Box(modifier.clip(Form.card).background(tone.bg)) {
        // The same shape again, large and faint, running off the corner.
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomEnd) {
            Box(Modifier.offset(x = 22.dp, y = 34.dp).requiredSize(78.dp).background(tone.deep.copy(alpha = 0.5f), shape))
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ShapeMark(shape, tone, 36.dp) { Icon(icon, contentDescription = null, tint = tone.on, modifier = Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text(value, style = Type.title.copy(color = tone.on, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(label, style = Type.small.copy(color = tone.on, fontSize = 12.5.sp, lineHeight = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** One login in the accounts group: how much of each window is used, whichever way its engine counts. */
internal data class AccountLine(val engine: String, val name: String, val active: Boolean, val signIn: Boolean, val windows: List<Pair<String, Int>>)

internal object AccountLines {
    fun of(claude: List<AccountInfo>, codex: List<CodexAccountInfo>, gemini: List<GeminiAccountInfo>, usage: UsageSnapshot? = null): List<AccountLine> =
        claude.map { a ->
            // The server's own live reading is for the account in use; another's is its last.
            val windows = a.lastUsage?.windows?.takeIf { it.isNotEmpty() } ?: usage?.windows?.takeIf { a.active }.orEmpty()
            AccountLine(Engines.CLAUDE, named(a.name, a.configDir, a.email, "Claude"), a.active && claude.size > 1, !a.signedIn || a.loginExpired,
                listOfNotNull(windows["five_hour"]?.utilization?.let { "5h" to percent(it) }, windows["seven_day"]?.utilization?.let { "7d" to percent(it) }))
        } + codex.map { a ->
            AccountLine(Engines.CODEX, named(a.name, a.configDir, a.email, "Codex"), a.active && codex.size > 1, !a.signedIn || a.loginExpired,
                a.lastUsage?.limits.orEmpty().take(2).map { Engines.codexWindowLabel(it) to percent(it.usedPercent) })
        } + gemini.map { a ->
            val quotas = a.lastUsage?.quotas.orEmpty()
            // Gemini says what is left; here every account says what is used.
            val own = quotas.filter { it.group.contains("gemini", ignoreCase = true) }.ifEmpty { quotas }
            AccountLine(Engines.GEMINI, named(a.name, a.configDir, a.email, "Gemini"), a.active && gemini.size > 1, !a.signedIn || a.loginExpired,
                own.map { Engines.windowLabel(it.window) to percent(100 - it.remaining) }.sortedBy { it.first != "5h" }.take(2))
        }

    private fun percent(used: Double) = used.coerceIn(0.0, 100.0).roundToInt()

    /** The login with no name of its own is called by its address, or its engine. */
    private fun named(name: String, dir: String?, email: String?, engine: String) =
        if (dir == null && name == "default") email?.substringBefore('@')?.ifBlank { null } ?: engine else name
}

/** Every account's limits; a tap goes to where accounts are set up. */
@Composable
internal fun ServerAccounts(store: Store, onOpen: () -> Unit) {
    val claude by store.accounts.collectAsState()
    val codex by store.codexAccounts.collectAsState()
    val gemini by store.geminiAccounts.collectAsState()
    val usage by store.usage.collectAsState()
    LaunchedEffect(Unit) {
        runCatching { store.refreshOptions() }
        runCatching { store.refreshCodex() }
        runCatching { store.refreshGemini() }
    }
    val lines = AccountLines.of(claude, codex, gemini, usage)
    if (lines.isEmpty()) return
    Column {
        GroupTitle("Accounts")
        Group(lines.map { a -> { AccountRow(a, onOpen) } }, inset = 54.dp)
    }
}

@Composable
private fun AccountRow(a: AccountLine, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 50.dp).padding(start = 11.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        EngineMark(a.engine, 32.dp)
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(a.name, style = Type.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (a.active) Icon(Icons.Rounded.CheckCircle, contentDescription = "In use", tint = Palette.accent, modifier = Modifier.size(16.dp))
        }
        if (a.signIn) Text("Sign in", style = Type.small.copy(color = Palette.error, fontWeight = FontWeight.SemiBold))
        else for ((label, used) in a.windows) Column(Modifier.width(74.dp)) {
            Row {
                Text(label, style = Type.small.copy(fontSize = 12.sp, lineHeight = 16.sp), modifier = Modifier.weight(1f))
                Text("$used%", style = Type.small.copy(color = Palette.text, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold))
            }
            UseBar(used / 100f)
        }
    }
}

/** What the tiles leave out: one line each, with a bar for what can fill up. */
@Composable
internal fun ServerRest(s: ServerStats, uptime: String, titles: Map<String, String>) {
    val rows = mutableListOf<@Composable () -> Unit>()
    s.disk?.let { d -> rows += { RestRow("Disk", "${bytes(d.totalBytes - d.freeBytes)} of ${bytes(d.totalBytes)}", part(d.totalBytes - d.freeBytes, d.totalBytes)) } }
    if (s.swap.totalBytes > 0) rows += { RestRow("Swap", "${bytes(s.swap.totalBytes - s.swap.freeBytes)} of ${bytes(s.swap.totalBytes)}", part(s.swap.totalBytes - s.swap.freeBytes, s.swap.totalBytes)) }
    rows += { RestRow("Load", s.load.joinToString("  ") { String.format(Locale.ROOT, "%.1f", it) } + " · ${s.cores} cores") }
    s.tokens?.let { t ->
        rows += { RestRow("Tokens this hour", "${compactCount(t.lastHour.processed)} · ${t.calls.lastHour} calls") }
        rows += { RestRow("From cache", compactCount(t.lastHour.cacheRead)) }
    }
    rows += { RestRow("Uptime", uptime) }
    Column {
        GroupTitle("Machine")
        Group(rows)
    }
    val busy = s.tokens?.bySession.orEmpty()
    if (busy.isNotEmpty()) Column {
        GroupTitle("Busiest chats, last 5 min")
        Group(busy.map { b -> { RestRow(titles[b.sessionId] ?: b.sessionId.take(8), compactCount(b.processed)) } })
    }
}

private fun part(used: Long, whole: Long): Float = if (whole > 0) (used.toDouble() / whole).toFloat() else 0f

@Composable
private fun RestRow(name: String, value: String, fraction: Float? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(name, style = Type.body.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(value, style = Type.small, maxLines = 1)
        fraction?.let { UseBar(it, Modifier.width(56.dp)) }
    }
}
