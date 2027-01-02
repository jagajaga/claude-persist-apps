package me.jagajaga.persist.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import me.jagajaga.persist.Container
import me.jagajaga.persist.data.SessionInfo
import me.jagajaga.persist.platform.LocalContainer
import me.jagajaga.persist.ui.chat.Engines
import me.jagajaga.persist.ui.list.ChatGrouping
import me.jagajaga.persist.ui.list.ChatOrder
import androidx.compose.material.icons.automirrored.filled.ArrowBack

/** The desktop window's own state: the sidebar, how wide it is and whether it is there. */
@Stable
class DeskWindow(private val c: Container) {
    var width by mutableStateOf(Layout.sidebarWidth(c.settings.sidebarWidth.dp))
        private set
    private var wanted by mutableStateOf(c.settings.sidebarShown)

    /** The window is too narrow for a sidebar beside a chat: it comes over the chat when asked for. */
    var narrow by mutableStateOf(false)
    var over by mutableStateOf(false)

    val beside get() = wanted && !narrow

    /** Something asked to type in the search field, counted so each ask is heard. */
    var searches by mutableStateOf(0)

    fun toggle() {
        if (narrow) {
            over = !over
        } else {
            wanted = !wanted
            c.settings.sidebarShown = wanted
        }
    }

    fun search() {
        if (narrow) over = true else if (!wanted) toggle()
        searches++
    }

    fun resize(by: Dp) {
        width = Layout.sidebarWidth(width + by)
    }

    fun keepWidth() {
        c.settings.sidebarWidth = width.value.toInt()
    }
}

val LocalDeskWindow = staticCompositionLocalOf<DeskWindow?> { null }

/** Height of the row along the top of every pane: the window is dragged by it, and the traffic lights sit in it. */
val BAR_HEIGHT = 52.dp

/** How much of a pane its glass bars cover at the top and the bottom: what scrolls there starts and ends clear of them. */
val LocalPaneInsets = androidx.compose.runtime.compositionLocalOf { PaddingValues(0.dp) }

/** What the glass over this pane looks through to. */
val LocalBehind = staticCompositionLocalOf<Backdrop?> { null }

/**
 * A desktop window: the sidebar from edge to edge, with the server's pulse at
 * its foot, and beside it what is open. [pane] fills whatever the sidebar
 * leaves. Nothing is drawn behind the sidebar, so that the Mac's glass shows.
 */
@Composable
internal fun DeskShell(window: DeskWindow, sidebar: @Composable () -> Unit, status: @Composable () -> Unit, pane: @Composable () -> Unit) {
    val desk = LocalContainer.current.platform.desk ?: return
    val side: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { sidebar() }
            HorizontalDivider(color = Palette.raised, thickness = 0.5.dp)
            status()
        }
    }
    val beside = window.width.takeIf { window.beside }
    LaunchedEffect(beside) { desk.sidebarBeside(beside) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = !Layout.sidebarFits(maxWidth)
        SideEffect {
            window.narrow = narrow
            if (!narrow) window.over = false
        }
        Row(Modifier.fillMaxSize()) {
            if (window.beside) {
                Box(Modifier.width(window.width).fillMaxHeight().then(if (desk.sidebarGlass) Modifier else Modifier.background(Palette.sidebar))) { side() }
                VerticalDivider(color = Palette.hairline, thickness = 0.5.dp)
            }
            Box(Modifier.weight(1f).fillMaxHeight().background(Palette.page)) { pane() }
        }
        if (window.beside) {
            // A few pixels either side of the line, so it can be caught.
            val density = LocalDensity.current
            Box(
                with(desk) { Modifier.offset(x = window.width - 3.dp).width(7.dp).fillMaxHeight().resizePointer() }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(onDragEnd = window::keepWidth) { change, by ->
                            change.consume()
                            window.resize(with(density) { by.toDp() })
                        }
                    }
                    .semantics { contentDescription = "Sidebar width" },
            )
        }
        if (window.narrow && window.over) {
            me.jagajaga.persist.platform.BackHandler { window.over = false }
            Box(Modifier.fillMaxSize().background(Palette.scrim).pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent().changes.forEach { if (it.pressed) window.over = false; it.consume() } } } })
            Box(Modifier.width(window.width).fillMaxHeight().background(Palette.sidebar)) {
                side()
                VerticalDivider(color = Palette.border, modifier = Modifier.align(Alignment.CenterEnd))
            }
        }
    }
}

/**
 * A pane whose bars are glass: [content] fills it from edge to edge and is seen passing under
 * [bars] at the top, which are [head] high, and [foot] at the bottom, as high as it needs to be.
 * What must not end up under them keeps to [LocalPaneInsets].
 */
@Composable
fun GlassPane(head: androidx.compose.ui.unit.Dp, bars: @Composable () -> Unit, foot: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val page = Palette.page
    val none = page.copy(alpha = 0f)
    val behind = rememberBackdrop(page)
    var footHeight by remember { mutableStateOf(116.dp) }
    Box(modifier.fillMaxSize().clipToBounds()) {
        CompositionLocalProvider(LocalPaneInsets provides PaddingValues(top = head, bottom = footHeight)) {
            Box(Modifier.fillMaxSize().seenThroughGlass(behind)) { content() }
        }
        // What slides under the title fades into the page; so does what comes out below the message box.
        if (head > 20.dp) Box(Modifier.fillMaxWidth().height(head - 20.dp).background(Brush.verticalGradient(0f to page, 0.62f to page, 1f to none)))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp).background(Brush.verticalGradient(0f to none, 0.75f to page, 1f to page)))
        CompositionLocalProvider(LocalBehind provides behind) {
            Column(Modifier.testTag("pane-bars").fillMaxWidth()) { bars() }
            Column(
                Modifier.testTag("pane-foot").align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { footHeight = with(density) { it.height.toDp() } },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { foot() }
        }
    }
}

/** A bar over a list that starts right below it: what scrolls up to it fades out instead of being cut off. */
@Composable
fun Modifier.scrollEdge(): Modifier {
    if (!Form.desktop) return this
    val page = Palette.page
    return zIndex(1f).drawBehind {
        val fade = 14.dp.toPx()
        drawRect(page)
        drawRect(Brush.verticalGradient(listOf(page, page.copy(alpha = 0f)), startY = size.height, endY = size.height + fade), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height), size = androidx.compose.ui.geometry.Size(size.width, fade))
    }
}

/**
 * The row along the top of a pane. The window has no title bar, so this is
 * it: dragging it moves the window, and with the sidebar away it leaves room
 * for the window's buttons and offers the sidebar back.
 */
@Composable
fun PaneBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val desk = LocalContainer.current.platform.desk ?: return
    val window = LocalDeskWindow.current
    val alone = window != null && !window.beside
    Row(
        with(desk) { modifier.movesWindow() }.fillMaxWidth().height(BAR_HEIGHT).padding(start = if (alone) desk.buttonsInset else 0.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (alone) SidebarButton(Modifier.padding(start = 8.dp))
        content()
    }
}

@Composable
private fun SidebarButton(modifier: Modifier = Modifier) {
    val window = LocalDeskWindow.current ?: return
    IconButton(onClick = window::toggle, modifier = modifier) { Icon(MacIcons.Sidebar, contentDescription = "Sidebar", tint = Palette.muted, modifier = Modifier.size(18.dp)) }
}

/** The top of an opened file: back, and what the viewer puts after it. */
@Composable
fun ViewerBar(onClose: () -> Unit, tint: androidx.compose.ui.graphics.Color = Palette.icon, content: @Composable RowScope.() -> Unit) {
    val back: @Composable () -> Unit = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tint) } }
    if (Form.desktop) PaneBar {
        Spacer(Modifier.width(8.dp))
        back()
        Spacer(Modifier.width(6.dp))
        content()
    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        back()
        content()
    }
}

/**
 * The top of a screen: its name, and the way back where there is one. On a
 * desktop the sidebar is the way between screens, so [back] is drawn only for
 * one that was opened from another ([deep]).
 */
@Composable
fun ScreenTitle(title: String, back: (() -> Unit)?, deep: Boolean = true, detail: String? = null, action: (@Composable () -> Unit)? = null) {
    val words: @Composable () -> Unit = {
        Column {
            Text(title, style = Type.title.copy(fontWeight = FontWeight.SemiBold))
            detail?.let { Text(it, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
    val arrow: @Composable () -> Unit = {
        if (back != null) IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
    }
    if (Form.desktop) {
        PaneBar(Modifier.scrollEdge()) {
            Spacer(Modifier.width(if (deep && back != null) 8.dp else 20.dp))
            if (deep) arrow()
            if (deep && back != null) Spacer(Modifier.width(6.dp))
            words()
            if (action != null) {
                Spacer(Modifier.weight(1f))
                action()
                Spacer(Modifier.width(8.dp))
            }
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(start = if (back != null) 4.dp else 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            arrow()
            words()
            if (action != null) {
                Spacer(Modifier.weight(1f))
                action()
            }
        }
    }
}

/** What the sidebar can ask for. */
class SidebarActions(
    val go: (String) -> Unit,
    val open: (SessionInfo) -> Unit,
    val newChat: () -> Unit,
    val newHere: (SessionInfo) -> Unit,
    val fork: (SessionInfo) -> Unit,
    val rename: (SessionInfo, String) -> Unit,
    val delete: (SessionInfo) -> Unit,
)

/** The way around the app: its places, then every chat, then Settings. */
@Composable
internal fun Sidebar(c: Container, route: String?, selected: String?, actions: SidebarActions, banner: @Composable () -> Unit) {
    val desk = c.platform.desk ?: return
    val window = LocalDeskWindow.current ?: return
    val sessions by c.store.sessions.collectAsState()
    val viewed by c.store.viewed.collectAsState()
    val geminiModels by c.store.geminiModels.collectAsState()
    val codexModels by c.store.codexModels.collectAsState()
    var query by remember { mutableStateOf("") }
    var grouping by remember { mutableStateOf(ChatGrouping.entries.firstOrNull { it.name == c.settings.chatGrouping } ?: ChatGrouping.Recent) }
    var renaming by remember { mutableStateOf<SessionInfo?>(null) }
    var deleting by remember { mutableStateOf<SessionInfo?>(null) }
    val found = remember(sessions, query) { ChatOrder.matching(sessions, query) }
    val list = rememberLazyListState()

    val heads by c.store.heads.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(
            with(desk) { Modifier.movesWindow() }.fillMaxWidth().height(BAR_HEIGHT).padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SidebarButton()
            IconButton(onClick = actions.newChat) { Icon(MacIcons.Compose, contentDescription = "New chat", tint = Palette.muted, modifier = Modifier.size(18.dp)) }
        }
        SearchField(query, { query = it }, asked = window.searches, onEnter = { found.firstOrNull()?.let(actions.open) }, Modifier.padding(horizontal = 10.dp))
        Spacer(Modifier.height(8.dp))
        Column(Modifier.padding(horizontal = 10.dp)) {
            Place("Feed", MacIcons.Feed, route == "feed") { actions.go("feed") }
            Place("Files", MacIcons.Folder, route == "files") { actions.go("files") }
            Place("Server", MacIcons.Server, route == "server") { actions.go("server") }
        }
        Row(Modifier.fillMaxWidth().padding(start = 19.dp, end = 12.dp, top = 12.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Chats", style = Type.tiny.copy(color = Palette.muted, fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.weight(1f))
            var choosing by remember { mutableStateOf(false) }
            fun name(choice: ChatGrouping) = if (choice == ChatGrouping.Recent) "Recent" else "By project"
            Box {
                Row(Modifier.clip(RoundedCornerShape(6.dp)).hoverFill().clickable(onClickLabel = "Arrange chats") { choosing = true }.padding(start = 7.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name(grouping), style = Type.tiny.copy(color = Palette.muted, fontWeight = FontWeight.Medium))
                    Icon(MacIcons.Choose, contentDescription = null, tint = Palette.muted, modifier = Modifier.padding(start = 2.dp).size(11.dp))
                }
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    for (choice in ChatGrouping.entries) MenuLine((if (choice == grouping) "✓  " else "     ") + name(choice)) {
                        choosing = false
                        grouping = choice
                        c.settings.chatGrouping = choice.name
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (found.isEmpty()) {
                Text(if (sessions.isEmpty()) "No chats yet" else "No chat matches", style = Type.small, modifier = Modifier.align(Alignment.TopCenter).padding(top = 20.dp))
            }
            val row: @Composable (SessionInfo, Boolean) -> Unit = { s, folder ->
                SidebarChat(
                    s,
                    doing = if (s.working) heads[s.id]?.line ?: "Working" else null,
                    detail = listOfNotNull(if (folder) s.folder else null, Engines.listModel(s, geminiModels, codexModels)).joinToString(" · "),
                    unread = s.lastActivityAt > (viewed[s.id] ?: 0L) && viewed.isNotEmpty(),
                    selected = s.id == selected && route == "main",
                    onOpen = { actions.open(s) },
                ) { close ->
                    MenuLine("New chat in this folder") { close(); actions.newHere(s) }
                    MenuLine("Fork") { close(); actions.fork(s) }
                    MenuLine("Rename…") { close(); renaming = s }
                    HorizontalDivider(color = Palette.hairline, modifier = Modifier.padding(vertical = 4.dp))
                    MenuLine("Delete…", danger = true) { close(); deleting = s }
                }
            }
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
                if (grouping == ChatGrouping.Recent) {
                    items(ChatOrder.recent(found), key = { it.id }) { row(it, true) }
                } else for ((folder, chats) in ChatOrder.byProject(found)) {
                    item(key = "h:$folder") {
                        Text(folder, style = Type.tiny.copy(color = Palette.muted, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 9.dp, top = 10.dp, bottom = 3.dp))
                    }
                    items(chats, key = { it.id }) { row(it, false) }
                }
            }
            with(desk) { Scrollbar(list) }
        }
        banner()
        desk.UpdateNotice()
        // Import and Settings are in the menu bar (File, and the app menu's Settings…), as in any Mac app.
    }
    ChatEditDialogs(renaming, { renaming = null }, actions.rename, deleting, { deleting = null }, actions.delete)
}

/** One of the sidebar's places to go. */
@Composable
private fun Place(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .then(if (selected) Modifier.background(Palette.sidebarSelected) else Modifier.hoverFill())
            .clickable(onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Palette.sidebarSelectedText else Palette.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(9.dp))
        Text(label, style = Type.small.copy(color = if (selected) Palette.sidebarSelectedText else Palette.text), maxLines = 1)
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, asked: Int, onEnter: () -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(asked) { if (asked > 0) runCatching { focus.requestFocus() } }
    Row(
        modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp)).background(Palette.field).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MacIcons.Search, contentDescription = null, tint = Palette.muted, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text("Search", style = Type.small)
            BasicTextField(
                query,
                onQuery,
                singleLine = true,
                textStyle = Type.small.copy(color = Palette.text),
                cursorBrush = SolidColor(Palette.accent),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).enterConfirms(query.isNotBlank(), onEnter).semantics { contentDescription = "Search chats" },
            )
        }
        if (query.isNotEmpty()) {
            Box(Modifier.size(18.dp).clickable { onQuery("") }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = Palette.muted, modifier = Modifier.size(12.dp))
            }
        }
    }
}

/** A chat in the sidebar: its menu is the right button, or the dots that come with the mouse. */
@Composable
private fun SidebarChat(s: SessionInfo, /** What it is at, while it works. */ doing: String?, detail: String, unread: Boolean, selected: Boolean, onOpen: () -> Unit, menu: @Composable (close: () -> Unit) -> Unit) {
    var menuAt by remember { mutableStateOf<DpOffset?>(null) }
    val density = LocalDensity.current
    val source = remember { MutableInteractionSource() }
    val over by source.collectIsHoveredAsState()
    val lit = over || menuAt != null
    val main = if (selected) Palette.sidebarSelectedText else Palette.text
    val quiet = if (selected) Palette.sidebarSelectedText.copy(alpha = 0.75f) else Palette.muted
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .hoverable(source)
                .background(if (selected) Palette.sidebarSelected else if (lit) Palette.hover else Color.Transparent)
                .onRightClick(s.id) { at -> menuAt = with(density) { DpOffset(at.x.toDp(), at.y.toDp()) } }
                .clickable(onClick = onOpen)
                .semantics { this.selected = selected }
                .height(44.dp)
                .padding(start = 9.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EngineMark(Engines.of(s), 26.dp)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        s.title.ifBlank { "Untitled chat" },
                        style = Type.small.copy(color = main, fontWeight = if (unread || selected) FontWeight.SemiBold else FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                val line = doing ?: detail
                if (line.isNotEmpty()) Text(line, style = Type.tiny.copy(color = quiet), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(6.dp))
            if (lit) {
                Box(Modifier.size(24.dp).clip(RoundedCornerShape(4.dp)).clickable { menuAt = DpOffset(Dp.Infinity, 0.dp) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Chat menu", tint = quiet, modifier = Modifier.size(15.dp))
                }
            } else {
                // Only what wants a look has a sign: at work, failed, or not yet read.
                if (s.working) Spinner(quiet) else {
                    Text(ago(s.lastActivityAt), style = Type.tiny.copy(color = quiet), maxLines = 1)
                    val dot = if (s.status == "error") Palette.errorMark else if (unread) Palette.button else null
                    if (dot != null && !selected) Box(Modifier.padding(start = 5.dp).size(8.dp).background(dot, androidx.compose.foundation.shape.CircleShape).semantics { contentDescription = if (s.status == "error") "Failed" else "New" })
                }
            }
        }
        menuAt?.let { at ->
            // Under the pointer for a right click; under the dots for a click on them.
            val fromDots = at.x == Dp.Infinity
            Box(if (fromDots) Modifier.align(Alignment.BottomEnd) else Modifier.align(Alignment.TopStart).offset(at.x, at.y)) {
                DropdownMenu(expanded = true, onDismissRequest = { menuAt = null }) { menu { menuAt = null } }
            }
        }
    }
}
