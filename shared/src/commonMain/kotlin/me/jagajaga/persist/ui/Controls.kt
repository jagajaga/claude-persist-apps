package me.jagajaga.persist.ui

import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import me.jagajaga.persist.platform.LocalContainer

/*
 * The app's buttons, menus and sheets. On a phone each is exactly Material's;
 * on a desktop it is macOS's: a small capsule, filled rather than outlined, and
 * a sheet is a window in the middle instead of a panel from below. Every screen uses these
 * and never Material's own (ControlsGuardTest), so no screen is left behind.
 */

private val DeskShape = CircleShape
private val DeskButtonPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp)
private val DeskTextPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
private fun Modifier.deskButton() = if (Form.desktop) heightIn(min = 30.dp) else this

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    /** On a phone; a desktop's buttons are all one shape and size. */
    shape: Shape = ButtonDefaults.shape,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) = androidx.compose.material3.Button(
    onClick, modifier.deskButton(), enabled,
    shape = if (Form.desktop) DeskShape else shape,
    colors = colors,
    contentPadding = if (Form.desktop) DeskButtonPadding else contentPadding,
    content = content,
)

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    shape: Shape = ButtonDefaults.outlinedShape,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) = androidx.compose.material3.OutlinedButton(
    onClick, modifier.deskButton(), enabled,
    shape = if (Form.desktop) DeskShape else shape,
    // A Mac's ordinary button is a grey fill; the one prominent action is a filled [Button].
    colors = if (Form.desktop) ButtonDefaults.outlinedButtonColors(containerColor = Palette.raised, contentColor = Palette.text, disabledContainerColor = Palette.raised) else ButtonDefaults.outlinedButtonColors(),
    border = if (Form.desktop) null else border,
    contentPadding = if (Form.desktop) DeskButtonPadding else contentPadding,
    content = content,
)

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = androidx.compose.material3.TextButton(
    onClick, modifier.deskButton(), enabled,
    shape = if (Form.desktop) DeskShape else ButtonDefaults.textShape,
    contentPadding = if (Form.desktop) DeskTextPadding else ButtonDefaults.TextButtonContentPadding,
    content = content,
)

/** An icon to press: 48 dp for a finger; for a mouse a 28 dp circle that lights up under it. */
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (!Form.desktop) return androidx.compose.material3.IconButton(onClick, modifier, enabled, content = content)
    Box(
        modifier.size(28.dp).clip(DeskShape).hoverFill().clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f).padding(5.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** A menu at what was pressed; on a desktop with an edge, as it may lie on something of its own colour. */
@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    androidx.compose.material3.DropdownMenu(
        expanded, onDismissRequest, modifier,
        shape = if (Form.desktop) RoundedCornerShape(12.dp) else androidx.compose.material3.MenuDefaults.shape,
        containerColor = if (Form.desktop) Palette.menu else androidx.compose.material3.MenuDefaults.containerColor,
        border = if (Form.desktop) BorderStroke(0.5.dp, Palette.border) else null,
        content = content,
    )

@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    if (!Form.desktop) return androidx.compose.material3.DropdownMenuItem(text, onClick, modifier, trailingIcon = trailingIcon)
    Row(
        modifier.padding(horizontal = 5.dp).clip(RoundedCornerShape(7.dp)).hoverFill().clickable(onClick = onClick)
            .widthIn(min = 170.dp, max = 460.dp).fillMaxWidth().heightIn(min = 27.dp).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.weight(1f, fill = false)) { androidx.compose.material3.ProvideTextStyle(Type.small.copy(color = Palette.text)) { text() } }
        trailingIcon?.invoke()
    }
}

/** A line of a menu that is only words. */
@Composable
fun MenuLine(label: String, danger: Boolean = false, onClick: () -> Unit) =
    DropdownMenuItem(text = { Text(label, style = (if (Form.desktop) Type.small else Type.body).copy(color = if (danger) Palette.error else Palette.text)) }, onClick = onClick)

/** A panel with more to choose from: up from the bottom on a phone, a window over the middle on a desktop. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismissRequest: () -> Unit, full: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    if (!Form.desktop) {
        return androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            containerColor = Palette.surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = full),
            content = content,
        )
    }
    Dialog(onDismissRequest, LocalContainer.current.platform.desk?.dialog ?: DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(24.dp)
                .widthIn(max = SHEET_WIDTH)
                .fillMaxWidth()
                .heightIn(max = SHEET_HEIGHT)
                .clip(RoundedCornerShape(20.dp))
                .background(Palette.menu)
                .border(0.5.dp, Palette.border, RoundedCornerShape(20.dp))
                .padding(top = 14.dp),
            content = content,
        )
    }
}

/** A question over the app, or something short to fill in. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
) = androidx.compose.material3.AlertDialog(
    onDismissRequest, confirmButton,
    modifier = if (Form.desktop) Modifier.widthIn(max = 460.dp) else Modifier,
    dismissButton = dismissButton, title = title, text = text,
    properties = LocalContainer.current.platform.desk?.dialog ?: DialogProperties(),
)

/** On or off: Material's switch for a finger, a small one for a mouse. */
@Composable
fun Switch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    if (!Form.desktop) {
        return androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            // One UI's knob is white and as large when off; a thumb with something in it stays that size.
            thumbContent = if (Form.oneUi) ({ Box(Modifier.size(1.dp)) }) else null,
            colors = if (Form.oneUi) androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = Palette.onButton, uncheckedThumbColor = Palette.onButton, uncheckedTrackColor = Palette.switchOff, uncheckedBorderColor = Color.Transparent,
            ) else androidx.compose.material3.SwitchDefaults.colors(uncheckedThumbColor = Palette.switchOff, uncheckedBorderColor = Palette.switchOff),
        )
    }
    Box(
        Modifier.size(34.dp, 20.dp).clip(CircleShape)
            .background(if (checked) Palette.button else Palette.switchOff)
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(16.dp).background(Palette.onButton, CircleShape)) }
}

/**
 * One of a few short choices side by side, the chosen one filled. 40 dp tall
 * for a finger, 28 for a mouse; each choice is a radio button to a screen reader.
 */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (!Form.desktop) return ConnectedChoice(options, selected, onSelect, modifier)
    Row(modifier.clip(CircleShape).background(Palette.raised).padding(2.dp).selectableGroup()) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .then(if (on) Modifier.shadow(1.dp, CircleShape).background(Palette.thumb, CircleShape) else Modifier.clip(CircleShape).hoverFill())
                    .selectable(on, role = Role.RadioButton) { onSelect(i) }
                    .heightIn(min = 24.dp)
                    .widthIn(min = 44.dp)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Type.small.copy(color = Palette.text, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1)
            }
        }
    }
}

/** Choices joined into one row on a phone, the chosen one filled and round. */
@Composable
private fun ConnectedChoice(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val one = Form.oneUi
    Row(
        (if (one) modifier.background(Palette.raised, CircleShape).padding(3.dp) else modifier).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(if (one) 0.dp else 3.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .heightIn(min = if (one) 34.dp else 38.dp)
                    .widthIn(min = 52.dp)
                    .joinedChoice(i, options.size, on)
                    .selectable(on, role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Type.small.copy(color = joinedInk(on), fontWeight = FontWeight.SemiBold), maxLines = 1)
            }
        }
    }
}

/** One of a row of choices: filled when it is the one, or One UI's lighter thumb in a grey track. */
@Composable
internal fun Modifier.joinedChoice(index: Int, count: Int, on: Boolean): Modifier {
    if (!Form.oneUi) return clip(joinedShape(index, count, on)).background(if (on) Palette.button else Palette.raised)
    if (!on) return clip(CircleShape)
    // On dark the thumb is darker than its track: lighter would glare.
    return shadow(1.dp, CircleShape).clip(CircleShape).background(if (Palette.dark) Palette.page else Palette.surface)
}

@Composable
internal fun joinedInk(on: Boolean) = if (Form.oneUi) (if (on) Palette.text else Palette.muted) else if (on) Palette.onButton else Palette.text

/**
 * Answers to a question, joined into one row on its sand card. All alike, as
 * none of them is the app's to recommend; more than fit one line stand below
 * each other.
 * [quiet] ones, for a way out rather than an answer, have no fill.
 */
@Composable
fun JoinedButtons(labels: List<String>, modifier: Modifier = Modifier, enabled: Boolean = true, quiet: Boolean = false, ready: (Int) -> Boolean = { true }, onPick: (Int) -> Unit) {
    val stacked = labels.size > 3 || labels.any { it.length > 44 / labels.size }
    val one: @Composable (Int, Modifier, Shape) -> Unit = { i, size, shape ->
        val on = enabled && ready(i)
        Box(
            size.heightIn(min = 40.dp).alpha(if (on) 1f else 0.5f).clip(if (Form.oneUi) RoundedCornerShape(20.dp) else shape).background(if (quiet) Color.Transparent else if (Form.oneUi) Palette.raised else Palette.tones.sand.deep)
                .clickable(enabled = on, role = Role.Button) { onPick(i) }.padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) { Text(labels[i], style = Type.small.copy(color = if (Form.oneUi) Palette.text else Palette.tones.sand.on, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
    val gap = if (Form.oneUi) 8.dp else 3.dp
    if (stacked) Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        for (i in labels.indices) one(i, Modifier.fillMaxWidth(), groupShape(i, labels.size))
    } else Row(modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
        for (i in labels.indices) one(i, Modifier.weight(1f).fillMaxHeight(), joinedShape(i, labels.size))
    }
}

/** Button [index] of [count] joined side by side: round where the row ends, and all round when it is the one. */
fun joinedShape(index: Int, count: Int, on: Boolean = false): RoundedCornerShape {
    val left = if (on || index == 0) 20.dp else 8.dp
    val right = if (on || index == count - 1) 20.dp else 8.dp
    return RoundedCornerShape(topStart = left, bottomStart = left, topEnd = right, bottomEnd = right)
}

private val SHEET_WIDTH: Dp = 480.dp
private val SHEET_HEIGHT: Dp = 640.dp

/** Lit while the mouse is over it; nothing on a phone, where nothing hovers. */
@Composable
fun Modifier.hoverFill(on: Boolean = true): Modifier {
    if (!Form.desktop || !on) return this
    val source = remember { MutableInteractionSource() }
    val over by source.collectIsHoveredAsState()
    return hoverable(source).background(if (over) Palette.hover else androidx.compose.ui.graphics.Color.Transparent)
}

/** The right mouse button, with where it was pressed in this element. */
fun Modifier.onRightClick(key: Any?, onClick: (Offset) -> Unit): Modifier = pointerInput(key) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                event.changes.forEach { it.consume() }
                onClick(event.changes.first().position)
            }
        }
    }
}
