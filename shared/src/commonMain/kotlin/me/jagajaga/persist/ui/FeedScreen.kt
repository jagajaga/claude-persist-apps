package me.jagajaga.persist.ui

import me.jagajaga.persist.ui.chat.Joined
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.jagajaga.persist.data.FeedItem
import me.jagajaga.persist.data.Store
import me.jagajaga.persist.ui.chat.Engines
import me.jagajaga.persist.ui.chat.FeedEntry
import me.jagajaga.persist.ui.chat.FeedModel
import me.jagajaga.persist.ui.chat.ThreadItemView

/**
 * Every agent's conversation as one chat: what each is saying and doing, in
 * the order it happens, with the chat's name above each run of its messages.
 * Drawn with the chat screen's own pieces, so a tool card or a permission
 * reads -- and answers -- the same here as there.
 */
@Composable
fun FeedScreen(store: Store, items: List<FeedItem>, mainOnly: Boolean, onOpen: (String) -> Unit) {
    DisposableEffect(Unit) {
        store.wantFeed(true)
        onDispose { store.wantFeed(false) }
    }
    val sessions by store.sessions.collectAsState()
    val byId = remember(sessions) { sessions.associateBy { it.id } }
    val titles = remember(sessions) { sessions.associate { it.id to it.title } }
    val entries = remember(items, titles, mainOnly) { FeedModel.build(items, titles, mainOnly) }
    val running = remember(sessions) { FeedModel.recipients(sessions) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    // The chat a reply goes to: picked by tapping any of its messages or its name.
    var replyTo by remember { mutableStateOf<String?>(null) }

    // Like a chat: open on the newest, then follow while you are at the bottom.
    var landed by remember(mainOnly) { mutableStateOf(false) }
    LaunchedEffect(entries.size, mainOnly) {
        if (entries.isEmpty()) return@LaunchedEffect
        val last = listState.layoutInfo.totalItemsCount - 1
        val atBottom = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= last - 3 } ?: true
        if (!landed || atBottom) listState.scrollToItem(entries.size + 1)
        landed = true
    }

    val composer: @Composable () -> Unit = { FeedComposer(store, replyTo, byId[replyTo], running.map { it.id }) { replyTo = null } }
    val list: @Composable (Modifier) -> Unit = { room -> Box(room) {
        val under = LocalPaneInsets.current.calculateBottomPadding()
        if (entries.isEmpty()) Text("Nothing yet", style = Type.small, modifier = Modifier.align(Alignment.Center))
        me.jagajaga.persist.ui.chat.ReadingColumn(Modifier.fillMaxSize(), listState) { side ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = side, end = side, top = 10.dp, bottom = under + 10.dp),
            verticalArrangement = me.jagajaga.persist.ui.chat.threadGap(),
        ) {
            items(entries.size, key = { entries[it].key }) { index ->
                val entry = entries[index]
                when (entry) {
                    is FeedEntry.Header -> {
                        val session = byId[entry.sessionId]
                        ChatHeader(
                            entry,
                            session,
                            working = session?.working == true,
                            picked = entry.sessionId == replyTo,
                            onPick = { replyTo = entry.sessionId },
                            onOpen = { onOpen(entry.sessionId) },
                        )
                    }
                    is FeedEntry.Item -> {
                        val picked = entry.sessionId == replyTo
                        val joined = Joined.of((entries.getOrNull(index - 1) as? FeedEntry.Item)?.item, entry.item, (entries.getOrNull(index + 1) as? FeedEntry.Item)?.item)
                        Box(
                            Modifier
                                .padding(bottom = if (joined.after) 0.dp else 10.dp)
                                .fillMaxWidth()
                                .clickable { replyTo = entry.sessionId }
                                .then(if (picked) Modifier.drawBehind { drawRect(Palette.accent, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) }.padding(start = 9.dp) else Modifier),
                        ) {
                            ThreadItemView(
                                entry.item,
                                joined,
                                onPermission = { requestId, allow ->
                                    scope.launch { runCatching { store.answerPermission(entry.sessionId, requestId, allow) } }
                                },
                                onAnswers = { requestId, answers ->
                                    scope.launch { runCatching { store.answerPermission(entry.sessionId, requestId, true, answers) } }
                                },
                            )
                        }
                    }
                }
            }
        }
        }
    } }
    if (Form.desktop) return GlassPane(head = 0.dp, bars = {}, foot = composer) { list(Modifier.fillMaxSize()) }
    Column(Modifier.fillMaxSize().background(Palette.page).imePadding()) {
        list(Modifier.weight(1f).fillMaxWidth())
        composer()
    }
}

@Composable
fun FeedComposer(
    store: Store,
    selected: String?,
    chat: me.jagajaga.persist.data.SessionInfo?,
    recipients: List<String>,
    clear: () -> Unit,
) {
    key(selected) {
        if (selected != null) {
            Row((if (Form.desktop) Modifier.padding(horizontal = Form.edge).widthIn(max = Form.readingWidth) else Modifier.padding(horizontal = 16.dp)).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(chat?.title ?: "Chat unavailable", style = Type.small.copy(color = Palette.accent),
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = clear) { Text("Clear") }
            }
            if (chat != null) me.jagajaga.persist.ui.chat.SessionComposer(store, selected, chat)
        } else {
            me.jagajaga.persist.ui.chat.Composer(
                session = null, draftKey = "feed-all", oneLine = true, replying = false,
                ask = null, onAsked = {}, pill = "", filesDir = store.outgoingFilesDir,
                contextFill = null, agents = emptyList(), places = emptyList(), onStopAgent = {},
                onCompact = {}, onOptions = {}, onToggleBypass = {},
                enabled = recipients.isNotEmpty(), destination = "All · ${recipients.size}",
                hint = if (recipients.isEmpty()) "No running chats" else "Message all…",
            ) { text, images, files -> store.sendAll(recipients, text, images, files) }
        }
    }
}

/** Whose messages follow: tap the name to open that chat; tap a message to reply from here. */
@Composable
private fun ChatHeader(entry: FeedEntry.Header, session: me.jagajaga.persist.data.SessionInfo?, working: Boolean, picked: Boolean, onPick: () -> Unit, onOpen: () -> Unit) {
    if (!Form.desktop) {
        Row(
            Modifier.padding(top = 4.dp, bottom = 8.dp).fillMaxWidth().clip(CircleShape).background(if (picked) Palette.accentSoft else Palette.surface).clickable(onClick = onOpen).padding(start = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChatMark(session, 28.dp)
            val ink = if (picked) Palette.onAccentSoft else Palette.text
            Text(entry.title.ifBlank { "Untitled chat" }, style = Type.body.copy(color = ink, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(clock(entry.ts), style = Type.small.copy(color = if (picked) ink else Palette.muted))
            Text(
                if (picked) "Replying" else "Reply",
                style = Type.small.copy(color = if (picked) ink else Palette.accent, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.clip(CircleShape).clickable(onClick = onPick).padding(start = 6.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
            )
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().clip(Form.card).clickable(onClick = onOpen).padding(top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EngineMark(Engines.of(session), 22.dp)
        Spacer(Modifier.width(9.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                entry.title.ifBlank { "Untitled chat" },
                style = Type.body.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (working) {
                Spacer(Modifier.width(8.dp))
                Spinner(size = 14.dp)
            }
        }
        Text(clock(entry.ts), style = Type.small, modifier = Modifier.padding(horizontal = 6.dp))
        for ((word, act) in listOf((if (picked) "Replying" else "Reply") to onPick, "Open" to onOpen)) {
            Text(word, style = Type.small.copy(color = Palette.accent, fontWeight = FontWeight.Medium), modifier = Modifier.clip(CircleShape).hoverFill().clickable(onClick = act).padding(horizontal = 9.dp, vertical = 5.dp))
        }
    }
}

@Composable
fun MainOnlyButton(active: Boolean, toggle: () -> Unit) {
    if (!Form.desktop) {
        Box(
            Modifier.height(40.dp).clip(RoundedCornerShape(if (active && !Form.oneUi) 13.dp else 20.dp)).background(if (active) Palette.button else Palette.raised).clickable(onClick = toggle).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Main only", style = Type.small.copy(color = if (active) Palette.onButton else Palette.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)) }
        return
    }
    Row(
        Modifier.glass(null, 17.dp, if (active) Palette.button else androidx.compose.ui.graphics.Color.Unspecified).clip(CircleShape).hoverFill().clickable(onClick = toggle).height(34.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Main only", style = Type.small.copy(color = if (active) Palette.onButton else Palette.text, fontWeight = FontWeight.Medium))
    }
}
