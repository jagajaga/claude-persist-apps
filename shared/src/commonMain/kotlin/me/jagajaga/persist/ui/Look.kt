package me.jagajaga.persist.ui

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import me.jagajaga.persist.data.SessionInfo
import me.jagajaga.persist.ui.chat.Engines
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The phone's look, Material 3 Expressive kept compact: the pieces every phone
 * screen is built from. Rows of a list are one group with round ends and a
 * hair of page between them; what is round is a button; a scalloped shape
 * marks what a thing is. In the One UI look the same pieces are Samsung's:
 * white cards with lines between their rows, bright squares as marks, flat
 * icons as buttons. A desktop window has its own (Controls.kt, DeskShell.kt).
 */

/** A circle with [lobes] soft waves around its edge, [depth] of its radius deep. */
class Scallop(private val lobes: Int, private val depth: Float, private val turn: Float = 0f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val steps = 120
        for (k in 0..steps) {
            val t = k * 2 * PI / steps
            val r = 1 - depth + depth * cos(lobes * t)
            val x = size.width / 2 * (1 + r * cos(t + turn)).toFloat()
            val y = size.height / 2 * (1 + r * sin(t + turn)).toFloat()
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }

    companion object {
        val Cookie = Scallop(9, 0.06f)
        val Clover = Scallop(4, 0.13f, (PI / 4).toFloat())
        val Flower = Scallop(8, 0.12f)
        val Gem = Scallop(6, 0.07f)
        val all = listOf(Gem, Clover, Flower, Cookie)
    }
}

/** What an engine looks like, wherever a chat is shown: one shape, one hue, one icon. */
private class EngineLook(val shape: Shape, val tone: Tone, val icon: ImageVector)

private fun engineLook(engine: String?): EngineLook = when (engine) {
    Engines.CODEX -> EngineLook(Scallop.Clover, Palette.tones.codex, Icons.Rounded.Terminal)
    Engines.GEMINI -> EngineLook(Scallop.Flower, Palette.tones.gemini, Icons.Rounded.AutoAwesome)
    else -> EngineLook(Scallop.Cookie, Palette.tones.claude, Icons.Rounded.Emergency)
}

/** An icon on a scalloped shape. */
@Composable
fun ShapeMark(shape: Shape, tone: Tone, size: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Box(
        if (Form.oneUi || Form.desktop) modifier.size(size).background(if (Form.desktop) Brush.verticalGradient(listOf(tone.bg, tone.deep)) else Brush.linearGradient(listOf(tone.bg, tone.deep)), RoundedCornerShape(if (Form.desktop) 28 else 36)) else modifier.size(size).background(tone.deep, shape),
        contentAlignment = Alignment.Center,
    ) { content() }

@Composable
fun EngineMark(engine: String?, size: Dp, modifier: Modifier = Modifier) {
    val look = engineLook(engine)
    ShapeMark(look.shape, look.tone, size, modifier.semantics { contentDescription = Engines.name(engine) }) {
        Icon(look.icon, contentDescription = null, tint = look.tone.on, modifier = Modifier.size(size * 0.54f))
    }
}

/** A chat's engine, with a dot at its corner while it works or after it failed. */
@Composable
fun ChatMark(session: SessionInfo?, size: Dp, dot: Boolean = true) = Box {
    EngineMark(Engines.of(session), size)
    val failed = session?.status == "error"
    if (session != null && dot && (session.working || failed)) {
        Box(Modifier.align(Alignment.BottomEnd).background(Palette.surface, CircleShape).padding(1.5.dp)) {
            StatusDot(working = session.working, error = failed, modifier = Modifier.size(size * 0.27f))
        }
    }
}

/** Row [index] of [count] in a group: the group's outer corners round, those between rows nearly square. */
fun groupShape(index: Int, count: Int) = groupShape(index == 0, index == count - 1)

fun groupShape(first: Boolean, last: Boolean) = RoundedCornerShape(
    topStart = if (first) Form.cardCorner else INNER,
    topEnd = if (first) Form.cardCorner else INNER,
    bottomStart = if (last) Form.cardCorner else INNER,
    bottomEnd = if (last) Form.cardCorner else INNER,
)

private val INNER get() = if (Form.oneUi || Form.desktop) 0.dp else 5.dp

/** A row of a group: its corners, its ground, and what parts it from the next, a hair of page or, in One UI and on a Mac, a line from [inset] on. */
@Composable
fun Modifier.groupRow(index: Int, count: Int, inset: Dp = 14.dp, color: Color = Palette.surface): Modifier = groupRow(index == 0, index == count - 1, inset, color)

@Composable
fun Modifier.groupRow(first: Boolean, last: Boolean, inset: Dp = 14.dp, color: Color = Palette.surface): Modifier {
    val ground = padding(bottom = if (last || Form.oneUi || Form.desktop) 0.dp else 2.dp).clip(groupShape(first, last)).background(color)
    if (last || !(Form.oneUi || Form.desktop)) return ground
    val line = Palette.hairline
    return ground.drawWithContent {
        drawContent()
        drawRect(line, Offset(inset.toPx(), size.height - 1.dp.toPx()), Size(size.width - inset.toPx(), 1.dp.toPx()))
    }
}

/** From the edge of the phone to its cards. */
val PHONE_EDGE = 12.dp

/** A round button on the page: a place to go, or something to do here. */
@Composable
fun RoundButton(icon: ImageVector, description: String, modifier: Modifier = Modifier, size: Dp = 40.dp, color: Color = if (Form.oneUi) Color.Transparent else Palette.raised, tint: Color = Palette.text, onClick: () -> Unit) {
    Box(modifier.size(size).clip(CircleShape).background(color).clickable(onClickLabel = description, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(size * (if (Form.oneUi) 0.6f else 0.55f)))
    }
}

/**
 * A name and something about it on one line: the name has the room it needs,
 * and what follows the rest. With next to nothing left, that is dropped, or
 * with [always] the name gives way. [small] stands in for a detail that would
 * be cut to a few letters.
 */
@Composable
fun NameLine(modifier: Modifier = Modifier, always: Boolean = false, small: (@Composable () -> Unit)? = null, name: @Composable () -> Unit, detail: @Composable () -> Unit) {
    Layout(modifier = modifier, contents = listOf(name, detail, small ?: {})) { (names, full, short), constraints ->
        val width = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val needed = names.maxOfOrNull { it.maxIntrinsicWidth(constraints.maxHeight) } ?: 0
        fun wide(what: List<Measurable>) = what.sumOf { it.maxIntrinsicWidth(constraints.maxHeight) }
        val details = if (short.isNotEmpty() && width - needed - gap < minOf(wide(full), 64.dp.roundToPx())) short else full
        val wanted = wide(details)
        val least = minOf(wanted, 48.dp.roundToPx())
        val dropped = wanted == 0 || (!always && width - needed - gap < least)
        val kept = if (dropped) 0 else gap + least
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val first = names.map { it.measure(loose.copy(maxWidth = (width - kept).coerceAtLeast(0))) }
        val used = first.maxOfOrNull { it.width } ?: 0
        val rest = if (dropped) emptyList() else details.map { it.measure(loose.copy(maxWidth = (width - used - gap).coerceAtLeast(0))) }
        val height = maxOf((first + rest).maxOfOrNull { it.height } ?: 0, constraints.minHeight)
        layout(width, height) {
            val line = first.firstOrNull()?.get(FirstBaseline) ?: 0
            val top = (height - (first.maxOfOrNull { it.height } ?: 0)) / 2
            first.forEach { it.placeRelative(0, top) }
            // Both stand on one line, though one is smaller.
            rest.forEach {
                val own = it[FirstBaseline]
                it.placeRelative(used + gap, if (own == AlignmentLine.Unspecified) (height - it.height) / 2 else top + line - own)
            }
        }
    }
}

/** What a stretch of cards is about. */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = if (Form.oneUi) 14.dp else 3.dp, end = 3.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = (if (Form.oneUi) Type.small else Type.body).copy(color = Palette.muted, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        end()
    }
}

/** Rows drawn as one group. */
@Composable
fun Group(rows: List<@Composable () -> Unit>, modifier: Modifier = Modifier, inset: Dp = 14.dp) {
    Column(modifier) {
        rows.forEachIndexed { i, row -> Box(Modifier.fillMaxWidth().groupRow(i, rows.size, inset)) { row() } }
    }
}

/** A section of a form: a card of its own. On a desktop its contents are [deskGap] apart. */
@Composable
fun Section(deskGap: Dp = 6.dp, content: @Composable ColumnScope.() -> Unit) {
    val inside = Modifier.fillMaxWidth()
    Column(inside.background(Palette.surface, Form.card).padding(horizontal = if (Form.desktop) 16.dp else 14.dp, vertical = if (Form.desktop) 14.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(if (Form.desktop) deskGap else 6.dp), content = content)
}

/**
 * Work under way: a wave as far as [progress] goes and a straight track after
 * it, or a wave all along when nothing says how far. [moving], it flows; in
 * a list, where many work at once, it stands still, to save the battery.
 */
@Composable
fun WaveLine(progress: Float?, modifier: Modifier = Modifier, moving: Boolean = false) {
    val phase = remember { mutableFloatStateOf(0f) }
    if (moving) LaunchedEffect(Unit) { flow { phase.floatValue = it } }
    val color = Palette.accent
    val track = Palette.track
    Canvas(modifier.height(12.dp)) {
        val stroke = 3.5.dp.toPx()
        val from = stroke / 2
        val to = size.width - stroke / 2
        val end = if (progress == null) to else from + (to - from) * progress.coerceIn(0.12f, 1f)
        val middle = size.height / 2
        val wave = Path()
        // The phase is read while drawing, not composing: a step redraws the line, nothing else.
        val step = 1.5.dp.toPx()
        var x = from
        while (x <= end) {
            val y = middle + 2.6.dp.toPx() * sin((x - from) / 4.2.dp.toPx() - phase.floatValue)
            if (x == from) wave.moveTo(x, y) else wave.lineTo(x, y)
            x += step
        }
        val line = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(wave, color, style = line)
        val rest = end + 8.dp.toPx()
        if (rest < to) drawLine(track, Offset(rest, middle), Offset(to, middle), stroke, StrokeCap.Round)
    }
}

/** One wave passes in this long. */
private const val FLOW_MS = 1_600L

/**
 * Gives [step] the wave's phase, some 30 times a second however fast the
 * screen is: it moves half a dp a step, and twice as many cost twice the work. Still while the phone has its animations turned off.
 */
private suspend fun flow(step: (Float) -> Unit) {
    val motion = currentCoroutineContext()[MotionDurationScale]
    while (true) {
        if (motion?.scaleFactor == 0f) {
            step(0f)
            delay(1_000)
            continue
        }
        withInfiniteAnimationFrameMillis { step(((it % FLOW_MS) * 2 * PI / FLOW_MS).toFloat()) }
        delay(25)
    }
}

/** How much of something is used. */
@Composable
fun UseBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val color = when {
        fraction > 0.9f -> Palette.error
        fraction > 0.75f -> Palette.warn
        else -> Palette.accent
    }
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(Palette.track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).background(color, RoundedCornerShape(50)))
    }
}

/** How far work has come, in a row of a list: a short wave, or One UI's ring. */
@Composable
fun RowProgress(progress: Float?) {
    if (!Form.oneUi) return WaveLine(progress, Modifier.width(44.dp))
    val color = Palette.accent
    val track = Palette.track
    Canvas(Modifier.padding(start = 4.dp).size(20.dp)) {
        val line = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
        val edge = Offset(line.width / 2, line.width / 2)
        val inside = Size(size.width - line.width, size.height - line.width)
        drawArc(track, 0f, 360f, false, edge, inside, style = line)
        // Nothing says how far: a third of the way round stands for "at work".
        drawArc(color, -90f, 360 * (progress?.coerceIn(0.08f, 1f) ?: 0.33f), false, edge, inside, style = line)
    }
}

/** One UI's large title, in the middle, with a line under it; it scrolls away with what it heads. */
@Composable
fun BigTitle(title: String, detail: androidx.compose.ui.text.AnnotatedString) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = Type.title.copy(fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
        Text(detail, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
