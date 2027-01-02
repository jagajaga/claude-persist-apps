package me.jagajaga.persist.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.jagajaga.persist.ui.LocalGlass
import me.jagajaga.persist.ui.Palette
import me.jagajaga.persist.ui.PersistTheme
import me.jagajaga.persist.ui.Type
import me.jagajaga.persist.ui.glass
import me.jagajaga.persist.ui.rememberBackdrop
import me.jagajaga.persist.ui.seenThroughGlass

/** A made-up chat under tabs, a step line and a message box of glass: for pictures and for timing. */
@Composable
internal fun GlassScene(state: LazyListState, glass: Boolean = true) = PersistTheme {
    CompositionLocalProvider(LocalGlass provides if (glass) SkiaGlass else null) {
        val behind = rememberBackdrop(Palette.page)
        val blue = Color(if (Palette.dark) 0xFF0A84FF else 0xFF007AFF)
        Box(Modifier.fillMaxSize().background(Palette.page)) {
            LazyColumn(Modifier.fillMaxSize().seenThroughGlass(behind), state, contentPadding = PaddingValues(40.dp, 70.dp, 40.dp, 130.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(60) { i ->
                    when (i % 4) {
                        0 -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            Text("Make the beds wider and keep the path along the fence, please", Modifier.background(blue, RoundedCornerShape(18.dp)).padding(14.dp, 9.dp), color = Color.White, style = Type.body)
                        }
                        1 -> Text("The plan now has four beds of 1.2 m with a 60 cm path between them. Tomatoes stand on the south side, where the fence keeps the wind off, and the herbs are next to the kitchen door. I moved the compost to the shade and checked every distance against the photo.", style = Type.body, color = Palette.text)
                        2 -> Garden()
                        else -> Column(Modifier.fillMaxWidth().background(Palette.surface, RoundedCornerShape(12.dp)).padding(14.dp, 4.dp)) {
                            for (step in listOf("Read  garden/plan.ts", "Edit  garden/beds.ts", "Run  npm test")) Row(Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(14.dp).background(Palette.ok, CircleShape)); Text(step, style = Type.body, color = Palette.text)
                            }
                        }
                    }
                }
            }
            Row(Modifier.align(Alignment.TopCenter).padding(12.dp).fillMaxWidth().height(34.dp).glass(behind, 17.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((i, t) in listOf("Garden planner", "Faster search", "Weather service").withIndex()) Box(
                    Modifier.weight(1f).padding(3.dp).height(28.dp).then(if (i == 0) Modifier.background(Palette.text.copy(alpha = 0.10f), CircleShape) else Modifier), contentAlignment = Alignment.Center,
                ) { Text(t, style = Type.small, color = Palette.text, fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal) }
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(20.dp, 14.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.height(32.dp).glass(behind, 99.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text("Testing on a slow connection   2m 14s", style = Type.small, color = Palette.text) }
                Row(Modifier.fillMaxWidth().height(52.dp).glass(behind, 26.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Message Claude", Modifier.weight(1f), style = Type.body, color = Palette.muted)
                    Box(Modifier.size(34.dp).glass(behind, 17.dp, tint = blue))
                }
            }
        }
    }
}

/** A picture with edges and colours for the glass to bend. */
@Composable
private fun Garden() = Canvas(Modifier.fillMaxWidth(0.62f).height(230.dp).clip(RoundedCornerShape(14.dp))) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF8CC8F5), Color(0xFFF7E3B0))))
    drawCircle(Color(0xFFFFB030), 34.dp.toPx(), Offset(size.width * 0.78f, size.height * 0.28f))
    for ((i, c) in listOf(Color(0xFF5E9E6B), Color(0xFF3F7D4F), Color(0xFF2B5B3A)).withIndex()) {
        val y = size.height * (0.5f + i * 0.17f)
        drawPath(Path().apply { moveTo(0f, y); cubicTo(size.width * .3f, y - 70f, size.width * .6f, y + 60f, size.width, y - 30f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, c)
    }
    for (i in 0..11) drawCircle(Color(if (i % 2 == 0) 0xFFE8453C else 0xFFF2C12E), 7.dp.toPx(), Offset(size.width * (i + .5f) / 12, size.height * .9f))
}
