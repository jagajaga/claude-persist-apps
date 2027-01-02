package me.jagajaga.persist.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.jagajaga.persist.data.ChatHead
import me.jagajaga.persist.data.SessionInfo
import me.jagajaga.persist.data.Store
import me.jagajaga.persist.platform.BackHandler
import me.jagajaga.persist.ui.list.ChatGrouping
import me.jagajaga.persist.ui.list.ChatOrder

/**
 * Every chat, newest activity first across all projects, those at work in a
 * group of their own on top; or, at a tap, grouped by project the way the
 * editor's sidebar lists them. One line each.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ChatListScreen(
    store: Store,
    onOpen: (SessionInfo) -> Unit,
    /** To a chat's tasks, where its question is. */
    onAnswer: (SessionInfo) -> Unit,
    onImport: () -> Unit,
    onSettings: () -> Unit,
    onRename: (SessionInfo, String) -> Unit,
    onDelete: (SessionInfo) -> Unit,
    onNewHere: (SessionInfo) -> Unit,
    onFork: (SessionInfo) -> Unit,
    banner: @Composable () -> Unit = {},
) {
    val sessions by store.sessions.collectAsState()
    val viewed by store.viewed.collectAsState()
    val heads by store.heads.collectAsState()
    LaunchedEffect(Unit) {
        while (!me.jagajaga.persist.notify.AppVisibility.visible || store.refreshHeads()) delay(HEADS_EVERY_MS)
    }
    var menuFor by remember { mutableStateOf<SessionInfo?>(null) }
    var renaming by remember { mutableStateOf<SessionInfo?>(null) }
    var deleting by remember { mutableStateOf<SessionInfo?>(null) }
    // New activity since the chat was last on screen here.
    fun unread(s: SessionInfo) = s.lastActivityAt > (viewed[s.id] ?: 0L) && viewed.isNotEmpty()
    var grouping by rememberSaveable { mutableStateOf(ChatGrouping.Recent) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    fun endSearch() {
        searching = false
        query = ""
    }
    BackHandler(enabled = searching, onBack = ::endSearch)
    val found = remember(sessions, query) { ChatOrder.matching(sessions, query) }
    val groups = remember(found, grouping) {
        when (grouping) {
            ChatGrouping.Recent -> ChatOrder.recent(found).partition { it.working }.toList().map { null to it }
            ChatGrouping.Projects -> ChatOrder.byProject(found)
        }.filter { it.second.isNotEmpty() }
    }
    val asking = remember(heads, sessions) { ChatHead.asking(heads, sessions) }
    val tools: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(start = PHONE_EDGE, end = PHONE_EDGE, top = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (searching) {
                SearchBox(query, { query = it }, Modifier.weight(1f))
                RoundButton(Icons.Rounded.Close, "End search", onClick = ::endSearch)
            } else {
                // With large text these two scroll; the buttons beside them stay whole.
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Toggle("Recent", grouping == ChatGrouping.Recent) { grouping = ChatGrouping.Recent }
                    Toggle("By project", grouping == ChatGrouping.Projects) { grouping = ChatGrouping.Projects }
                }
                RoundButton(Icons.Rounded.Search, "Search chats") { searching = true }
                RoundButton(Icons.Rounded.Download, "Import a Claude Code session", onClick = onImport)
                RoundButton(Icons.Rounded.Settings, "Settings", onClick = onSettings)
            }
        }
    }
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize().background(Palette.page)) {
        if (!Form.oneUi || searching) tools()
        banner()
        if (found.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (sessions.isEmpty()) "No chats yet" else "No chat matches", style = Type.small) }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(start = PHONE_EDGE, end = PHONE_EDGE, bottom = NAV_ROOM),
        ) {
            // The list keeps its place by its first item. At the top that is this one (or the title),
            // so a question or a chat that arrives above the others comes into view, not out of it.
            if (!Form.oneUi || searching) item(key = "top") { Spacer(Modifier.height(1.dp)) }
            if (Form.oneUi && !searching) {
                item(key = "title") {
                    val working = sessions.count { it.working }
                    BigTitle("Chats", AnnotatedString(listOfNotNull(
                        if (working > 0) "$working working" else "${sessions.size} chats",
                        if (asking.isEmpty()) null else if (asking.size == 1) "1 question for you" else "${asking.size} questions for you",
                    ).joinToString(" · ")))
                }
                // Stays at the top once the title has gone; as wide as the screen, so that rows pass behind it.
                stickyHeader(key = "tools") {
                    Box(Modifier.layout { measurable, constraints ->
                        val edge = PHONE_EDGE.roundToPx()
                        val wide = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + 2 * edge, maxWidth = constraints.maxWidth + 2 * edge))
                        layout(constraints.maxWidth, wide.height) { wide.place(-edge, 0) }
                    }.background(Palette.page)) { tools() }
                }
            }
            if (!searching) asking.firstOrNull()?.let { (session, head) ->
                item(key = "asking") { AskRow(head.ask.orEmpty(), more = asking.size - 1, Modifier.padding(bottom = 8.dp)) { onAnswer(session) } }
            }
            groups.forEachIndexed { g, (folder, list) ->
                if (folder != null) item(key = "h:$folder") { GroupTitle(folder, Modifier.padding(top = if (g > 0) 12.dp else 2.dp)) }
                itemsIndexed(list, key = { _, s -> s.id }) { i, session ->
                    val last = i == list.lastIndex
                    ChatRow(
                        session,
                        detail = if (session.working) heads[session.id]?.line ?: "Working" else if (folder == null) session.folder else null,
                        progress = heads[session.id]?.progress,
                        unread = unread(session),
                        onMenu = { menuFor = session },
                        modifier = Modifier.padding(bottom = if (last && folder == null) 8.dp else 0.dp).groupRow(i, list.size, inset = 56.dp),
                    ) { onOpen(session) }
                }
            }
        }
    }
    menuFor?.let { target -> ChatMenu(target, onDismiss = { menuFor = null }, onNewHere = { onNewHere(target) }, onFork = { onFork(target) }, onRename = { renaming = target }, onDelete = { deleting = target }) }
    ChatEditDialogs(renaming, { renaming = null }, onRename, deleting, { deleting = null }, onDelete)
}

private const val HEADS_EVERY_MS = 8_000L

/** The newest question waiting on you, whichever chat asks it. */
@Composable
private fun AskRow(question: String, more: Int, modifier: Modifier, onAnswer: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(Form.card).background(Palette.warnSoft).clickable(onClick = onAnswer).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(Icons.Rounded.BackHand, contentDescription = null, tint = Palette.warnText, modifier = Modifier.size(17.dp))
        Text(question, style = Type.body.copy(color = Palette.warnText, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (more > 0) Text("+$more", style = Type.small.copy(color = Palette.warnText))
        Box(Modifier.height(36.dp).background(Palette.warnText, CircleShape).padding(horizontal = 15.dp), contentAlignment = Alignment.Center) {
            Text("Answer", style = Type.body.copy(color = Palette.warnSoft, fontWeight = FontWeight.SemiBold))
        }
    }
}

@Composable
private fun SearchBox(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(modifier.height(40.dp).background(Palette.raised, CircleShape).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Palette.muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Search chats", style = Type.body.copy(color = Palette.faint), maxLines = 1)
            BasicTextField(query, onQuery, singleLine = true, textStyle = Type.body, cursorBrush = SolidColor(Palette.accent), modifier = Modifier.fillMaxWidth().focusRequester(focus))
        }
    }
}

/** Renaming a chat, and deleting one: asked the same way from the phone's list and the desktop's sidebar. */
@Composable
internal fun ChatEditDialogs(
    renaming: SessionInfo?,
    onRenamed: () -> Unit,
    onRename: (SessionInfo, String) -> Unit,
    deleting: SessionInfo?,
    onDeleted: () -> Unit,
    onDelete: (SessionInfo) -> Unit,
) {
    renaming?.let { target ->
        var title by remember(target.id) { mutableStateOf(target.title) }
        me.jagajaga.persist.ui.AlertDialog(
            onDismissRequest = { onRenamed() },
            title = { Text("Rename chat") },
            text = { androidx.compose.material3.OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true, modifier = Modifier.enterConfirms(title.isNotBlank()) { onRename(target, title.trim()); onRenamed() }) },
            confirmButton = {
                me.jagajaga.persist.ui.TextButton(enabled = title.isNotBlank(), onClick = { onRename(target, title.trim()); onRenamed() }) { Text("Rename") }
            },
            dismissButton = { me.jagajaga.persist.ui.TextButton(onClick = { onRenamed() }) { Text("Cancel") } },
        )
    }
    deleting?.let { target ->
        me.jagajaga.persist.ui.AlertDialog(
            onDismissRequest = { onDeleted() },
            title = { Text("Delete this chat?") },
            text = { Text("\"${target.title}\" and its whole history are removed from the server. This can't be undone.", style = Type.body) },
            confirmButton = { me.jagajaga.persist.ui.TextButton(onClick = { onDelete(target); onDeleted() }) { Text("Delete", color = Palette.error) } },
            dismissButton = { me.jagajaga.persist.ui.TextButton(onClick = { onDeleted() }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatRow(session: SessionInfo, detail: String?, progress: Float?, unread: Boolean, onMenu: () -> Unit, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onMenu)
            .heightIn(min = if (Form.oneUi) 50.dp else 45.dp)
            // One UI shows no dots: holding the row opens its menu, as in Samsung's own lists.
            .padding(start = 11.dp, end = if (Form.oneUi) 15.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatMark(session, if (Form.oneUi) 34.dp else 30.dp, dot = !Form.oneUi || !session.working)
        Spacer(Modifier.width(11.dp))
        NameLine(Modifier.weight(1f), always = session.working, name = {
            Text(
                session.title.ifBlank { "Untitled chat" },
                style = Type.body.copy(fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }) { Text(detail.orEmpty(), style = if (session.working && Form.oneUi) Type.small.copy(color = Palette.accent) else Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Spacer(Modifier.width(8.dp))
        if (unread && !session.working) {
            Box(Modifier.size(7.dp).background(Palette.accent, CircleShape).semantics { contentDescription = "New since you looked" })
            Spacer(Modifier.width(6.dp))
        }
        if (session.working) RowProgress(progress) else Text(ago(session.lastActivityAt), style = Type.small, maxLines = 1)
        if (Form.oneUi) return@Row
        // The chat's menu, in plain sight: long-press opens it too, but nobody finds that.
        Box(Modifier.size(width = 34.dp, height = 45.dp).clip(CircleShape).clickable(onClick = onMenu), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Chat menu", tint = Palette.muted, modifier = Modifier.size(19.dp))
        }
    }
}

/** What can be done with a chat: another in its folder, a fork of it, rename, delete. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ChatMenu(
    session: SessionInfo,
    onDismiss: () -> Unit,
    onNewHere: () -> Unit,
    onFork: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Sheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(session.title, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp))
            Text(session.cwd, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp))
            MenuItem("New chat in this folder", "Starts fresh in ${session.cwd.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }}") { onDismiss(); onNewHere() }
            MenuItem("Fork", "A new chat that carries on from here; this one stays as it is") { onDismiss(); onFork() }
            MenuItem("Rename", null) { onDismiss(); onRename() }
            MenuItem("Delete", null, danger = true) { onDismiss(); onDelete() }
        }
    }
}

@Composable
private fun MenuItem(title: String, detail: String?, danger: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(title, style = Type.body.copy(color = if (danger) Palette.error else Palette.text))
        detail?.let { Text(it, style = Type.tiny, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}
