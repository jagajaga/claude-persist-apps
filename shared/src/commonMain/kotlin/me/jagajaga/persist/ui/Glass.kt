package me.jagajaga.persist.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * What lies under a pane's glass. The content goes in one box under [seenThroughGlass],
 * the glass over it in a sibling after it, never inside it: glass can't see itself.
 *
 *     val behind = rememberBackdrop(Palette.page)
 *     Box {
 *         LazyColumn(Modifier.fillMaxSize().seenThroughGlass(behind)) { … }
 *         Row(Modifier.align(Alignment.TopCenter).glass(behind, radius = 17.dp)) { … }
 *     }
 */
@Stable
interface Backdrop {
    fun source(on: Modifier): Modifier
    fun glass(on: Modifier, radius: Dp, ink: GlassInk, tint: Color): Modifier
}

/** Makes backdrops where the platform can bend what it has drawn; null (a phone) draws plain panels instead. */
val LocalGlass = staticCompositionLocalOf<(@Composable (base: Color) -> Backdrop)?> { null }

/** [base] is the colour behind content that leaves gaps. Null where there is no glass. */
@Composable
fun rememberBackdrop(base: Color): Backdrop? = LocalGlass.current?.invoke(base)

fun Modifier.seenThroughGlass(behind: Backdrop?): Modifier = behind?.source(this) ?: this

/**
 * A control made of glass, over [behind]. A [radius] beyond half the height is a capsule.
 * [tint] colours the glass itself, for the one prominent action. Without a backdrop it is a plain panel of the same shape.
 */
fun Modifier.glass(behind: Backdrop?, radius: Dp, tint: Color = Color.Unspecified, ink: GlassInk = Palette.glass): Modifier {
    if (behind != null) return behind.glass(this, radius, ink, tint)
    val shape = RoundedCornerShape(radius)
    return background(if (tint == Color.Unspecified) Palette.surface else tint, shape).border(1.dp, Palette.border, shape)
}
