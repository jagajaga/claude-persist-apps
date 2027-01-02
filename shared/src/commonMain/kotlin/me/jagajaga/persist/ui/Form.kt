package me.jagajaga.persist.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp

/** The looks a phone can wear, as Settings offers them: how things are shaped, beside the theme's light or dark. */
enum class Look(val id: String, val label: String) {
    Expressive("expressive", "Expressive"),
    OneUi("one-ui", "One UI");

    companion object {
        /** A stored id back to its look; nothing stored, or one from a later version, is the first. */
        fun of(id: String?): Look = entries.firstOrNull { it.id == id } ?: Expressive
    }
}

/**
 * Whether this is a window with a mouse and a keyboard, or a phone: the one
 * switch behind every size and shape that differs between them. Set once by
 * the [me.jagajaga.persist.Container] from its platform, before anything is drawn.
 */
object Form {
    var desktop = false

    /** Which of the phone's looks is on; Compose state, so a change repaints every screen at once. */
    var look: Look by mutableStateOf(Look.Expressive)
    val oneUi: Boolean get() = !desktop && look == Look.OneUi

    /** The phone's font, which its platform brings; letters it lacks (Cyrillic) come from the phone's own. */
    var expressiveFont: FontFamily = FontFamily.Default

    /** One UI is set in the phone's own font, as Samsung's apps are. */
    val font: FontFamily get() = if (oneUi) FontFamily.Default else expressiveFont

    /** Text and the message box stop growing here: longer lines are hard to read. */
    val readingWidth get() = if (desktop) 760.dp else androidx.compose.ui.unit.Dp.Infinity

    /** The corners of a card, wherever it is. */
    val cardCorner get() = if (desktop) 12.dp else if (oneUi) 24.dp else 18.dp
    val card get() = androidx.compose.foundation.shape.RoundedCornerShape(cardCorner)

    val tray get() = card

    /** A choice among a few, lit when it is the one. */
    val pill get() = androidx.compose.foundation.shape.RoundedCornerShape(if (desktop) 15.dp else 12.dp)

    /** Between the edge of the window and what is in it. */
    val edge get() = if (desktop) 24.dp else 14.dp
}
