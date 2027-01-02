package me.jagajaga.persist.ui

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The Mac window's icons: thin round-ended lines, as the system's own are.
 * (SF Symbols themselves may only be used through Apple's frameworks.)
 */
object MacIcons {
    val Sidebar = lines("Sidebar", box(3f, 4.5f, 18f, 15f, 3.2f), "M9.3 4.5v15")
    val Compose = lines(
        "Compose", "M12.5 5H7a3 3 0 0 0-3 3v9a3 3 0 0 0 3 3h9a3 3 0 0 0 3-3v-5.5",
        "M19.7 4.3a1.7 1.7 0 0 1 0 2.4L12.5 14 9.5 14.5 10 11.5l7.3-7.2a1.7 1.7 0 0 1 2.4 0z",
    )
    val Feed = lines("Feed", box(4f, 9f, 16f, 11f, 2.5f), "M6.5 6h11M8.5 3.2h7")
    val Folder = lines(
        "Folder",
        "M3.5 8V7a2.5 2.5 0 0 1 2.5-2.5h3.2c.7 0 1.3.3 1.8.8L12 6.5h6A2.5 2.5 0 0 1 20.5 9v8A2.5 2.5 0 0 1 18 19.5H6A2.5 2.5 0 0 1 3.5 17z", "M3.5 10.3h17",
    )
    val Server = lines("Server", box(3.5f, 4.5f, 17f, 6.5f, 2f), box(3.5f, 13f, 17f, 6.5f, 2f), "M7 7.75h.01M7 16.25h.01M11 7.75h6M11 16.25h6")
    val Search = lines("Search", ring(10.8f, 10.8f, 6.3f), "M15.5 15.5 20 20", weight = 2f)
    val Chat = lines("Chat", "M12 4.5c-4.7 0-8.5 3-8.5 6.8 0 2.2 1.2 4.1 3.2 5.3-.1 1-.6 2-1.3 2.8 1.7-.1 3.2-.7 4.3-1.5.7.1 1.5.2 2.3.2 4.7 0 8.5-3 8.5-6.8S16.7 4.5 12 4.5z")
    val Tasks = lines("Tasks", "M4 6.5l1.5 1.5L8 5.2M4 15.5 5.5 17 8 14.2M11.5 7H20M11.5 16H20")
    val Shield = lines("Shield", "M12 3.5 5 6v5.5c0 4.3 2.9 7.5 7 9 4.1-1.5 7-4.7 7-9V6z")
    val Branch = lines("Branch", ring(7f, 6f, 2f), ring(7f, 18f, 2f), ring(17f, 8f, 2f), "M7 8v8M17 10c0 3.5-5 3-9 5.5")
    val Agent = lines("Agent", box(5f, 8f, 14f, 10.5f, 3f), "M12 8V4.8M9.3 12.5v1M14.7 12.5v1")
    val Plus = lines("Plus", "M12 5v14M5 12h14", weight = 2f)
    val Up = lines("Up", "M12 19V5.5M6 11l6-6 6 6", weight = 2.4f)
    val Choose = lines("Choose", "M8 9.5 12 5.5l4 4M8 14.5l4 4 4-4", weight = 2.2f)

    private fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${2 * r - w}a$r $r 0 0 1 ${-r} ${-r}v${2 * r - h}a$r $r 0 0 1 $r ${-r}z"

    private fun ring(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun lines(name: String, vararg paths: String, weight: Float = 1.7f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            // Any solid colour: an Icon paints it in its own tint.
            for (d in paths) addPath(addPathNodes(d), stroke = SolidColor(Media.bg), strokeLineWidth = weight, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
}
