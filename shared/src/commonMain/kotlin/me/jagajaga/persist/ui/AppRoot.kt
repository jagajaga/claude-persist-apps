package me.jagajaga.persist.ui

import me.jagajaga.persist.ui.chat.Engines
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import me.jagajaga.persist.ui.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import me.jagajaga.persist.ui.IconButton
import me.jagajaga.persist.ui.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.navigation.NavType
import androidx.navigation.navArgument
import me.jagajaga.persist.ui.viewer.AppUriHandler
import me.jagajaga.persist.ui.viewer.ViewerScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.verticalScroll
import me.jagajaga.persist.ui.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import me.jagajaga.persist.net.ConnectionState
import me.jagajaga.persist.ui.ChatListScreen
import me.jagajaga.persist.ui.ConnectionBanner
import me.jagajaga.persist.ui.FeedScreen
import me.jagajaga.persist.ui.FilesScreen
import me.jagajaga.persist.ui.Palette
import me.jagajaga.persist.ui.PersistTheme
import me.jagajaga.persist.ui.ThemeChoice
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import me.jagajaga.persist.ui.StatsBar
import me.jagajaga.persist.ui.StatsScreen
import me.jagajaga.persist.ui.Type
import me.jagajaga.persist.ui.chat.ChatPager

import me.jagajaga.persist.AppCommand
import me.jagajaga.persist.Container
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.SideEffect
import me.jagajaga.persist.ui.viewer.uriEncode

/** No server yet (a fresh install, or an update from a version with one built in): ask for it first. */
/**
 * Where a chat opens: on its own screen on a phone, or beside the sidebar,
 * which stays, in a desktop window.
 */
internal class ChatNav(val nav: NavHostController) {
    /** The chat in view beside the sidebar; a switch between tabs moves it. */
    var selected by mutableStateOf<String?>(null)

    /** Counts chats opened from the sidebar: each is a new pager, a switch is not. */
    var opened by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /** The tabs of the chat in view, while there is one, for the keys that move between and close them. */
    var tabs: me.jagajaga.persist.ui.chat.TabKeys? = null

    fun open(id: String) {
        if (!Form.desktop) return nav.navigate("chat/$id")
        if (id != selected) {
            selected = id
            opened++
        }
        if (nav.currentDestination?.route != "main") nav.popBackStack("main", inclusive = false)
    }

    /** From a screen that made the chat (New chat, Import): that screen goes, the chat opens. */
    fun openInstead(id: String) {
        if (Form.desktop) open(id) else { nav.popBackStack(); nav.navigate("chat/$id") }
    }

    /** A place in the sidebar: in place of any other, with the chat still under it. */
    fun go(route: String) = nav.navigate(route) {
        popUpTo("main")
        launchSingleTop = true
    }
}

private val LocalChats = androidx.compose.runtime.staticCompositionLocalOf<ChatNav> { error("no ChatNav") }

/**
 * The whole app, on any platform. [onNothingToClose] is what "close"
 * (Cmd+W) does when no chat is open to close: a desktop hides its window.
 */
@Composable
fun Root(c: Container, onNothingToClose: () -> Unit = {}) {
    var hasServer by remember { mutableStateOf(c.settings.hasServer) }
    if (hasServer) {
        App(c, onNothingToClose)
    } else {
        me.jagajaga.persist.ui.ServerSetupScreen(c) {
            hasServer = true
            c.onForeground()
        }
    }
}

@Composable
private fun App(c: Container, onNothingToClose: () -> Unit) {
    me.jagajaga.persist.ui.Pulse.Driver()
    val nav = rememberNavController()
    val chats = remember(nav) { ChatNav(nav) }
    val window = remember { DeskWindow(c) }
    val state by c.gateway.state.collectAsState()
    val outgoing by c.store.outgoing.collectAsState()
    val entry = nav.currentBackStackEntryAsState().value
    val route = entry?.destination?.route
    // The NavHost sits inside BoxWithConstraints, which composes it during
    // layout: effects here run before it has set its graph, and navigating
    // then throws. Nothing navigates until there is a destination.
    val ready = route != null

    // A tapped notification: straight to its chat.
    val pending by c.pendingOpen.collectAsState()
    LaunchedEffect(pending, ready) {
        if (ready) pending?.let { id ->
            // Over whatever is open, a chat included: back to the list, then
            // that chat. "Single top" kept a chat already on screen there,
            // so a notification for another chat opened the wrong one.
            if (Form.desktop) chats.open(id) else nav.navigate("chat/$id") { popUpTo("main") }
            c.pendingOpen.value = null
        }
    }

    // The menu bar and its shortcuts, on a desktop.
    LaunchedEffect(nav) {
        c.commands.collect { command ->
            val at = nav.currentDestination?.route ?: return@collect
            when (command) {
                AppCommand.NewChat -> if (at != "new") chats.go("new")
                AppCommand.Settings -> if (at != "settings") chats.go("settings")
                AppCommand.Import -> if (at != "import") chats.go("import")
                AppCommand.Feed -> if (at != "feed") chats.go("feed")
                AppCommand.Files -> if (at != "files") chats.go("files")
                AppCommand.Server -> if (at != "server") chats.go("server")
                AppCommand.ToggleSidebar -> window.toggle()
                AppCommand.Search -> window.search()
                AppCommand.NextChat -> if (at == "main") chats.tabs?.step?.invoke(1)
                AppCommand.PreviousChat -> if (at == "main") chats.tabs?.step?.invoke(-1)
                AppCommand.CloseChat -> when {
                    at != "main" -> nav.popBackStack()
                    chats.selected != null -> chats.tabs?.close?.invoke() ?: run { chats.selected = null }
                    else -> onNothingToClose()
                }
                AppCommand.Back -> if (at != "main") nav.popBackStack()
                AppCommand.SignIn -> if (at != "login") nav.navigate("login")
                AppCommand.ReopenChat -> {
                    val tabs = chats.tabs
                    if (at == "main" && tabs != null) tabs.reopen() else c.store.reopenTab()?.let { chats.open(it.first) }
                }
                AppCommand.Tab1, AppCommand.Tab2, AppCommand.Tab3, AppCommand.Tab4, AppCommand.Tab5,
                AppCommand.Tab6, AppCommand.Tab7, AppCommand.Tab8, AppCommand.LastTab ->
                    if (at == "main") chats.tabs?.pick?.invoke(command.tab ?: 1)
            }
        }
    }

    // An expired Authelia session takes you to its login, once, by itself.
    LaunchedEffect(state, ready) {
        if (ready && state is ConnectionState.NeedsLogin && route != "login") nav.navigate("login")
    }

    val sending by c.store.sendStatus.collectAsState()
    val banner: @Composable () -> Unit = {
        ConnectionBanner(
            state = state,
            queued = outgoing.size,
            onLogin = { nav.navigate("login") },
            onRetry = { c.gateway.reconnectNow() },
            sending = sending,
            onSendNow = { c.store.sendNow() },
        )
    }

    val uriHandler = remember(nav) {
        AppUriHandler(
            openExternal = { c.platform.openInBrowser(it) },
            openFile = { path, line -> nav.navigate("view?path=" + uriEncode(path) + (line?.let { "&line=$it" } ?: "")) },
        )
    }
    // Every link in the app goes through this, whatever Compose would do with it.
    val systemHandler = LocalUriHandler.current
    DisposableEffect(uriHandler) {
        me.jagajaga.persist.ui.viewer.LinkRouter.handler = uriHandler
        me.jagajaga.persist.ui.viewer.LinkRouter.fallback = { runCatching { systemHandler.openUri(it) } }
        onDispose { if (me.jagajaga.persist.ui.viewer.LinkRouter.handler === uriHandler) me.jagajaga.persist.ui.viewer.LinkRouter.handler = null }
    }
    CompositionLocalProvider(LocalUriHandler provides uriHandler, LocalChats provides chats, LocalDeskWindow provides window.takeIf { Form.desktop }) {
        if (Form.desktop) {
            val scope = rememberCoroutineScope()
            val actions = remember(c, chats) { sidebarActions(c, chats, window, scope) }
            DeskShell(
                window,
                sidebar = { Sidebar(c, route, chats.selected, actions, banner) },
                status = { StatsBar(c.store, chats.selected.takeIf { route == "main" }, onOpen = { chats.go("server") }) },
            ) { Screens(c, nav, chats, banner) }
        } else {
            Column(Modifier.fillMaxSize().background(Palette.page).statusBarsPadding()) {
                val chatId = if (route == "chat/{id}") entry?.savedStateHandle
                    ?.getStateFlow("shownChat", entry.arguments?.getString("id"))?.collectAsState()?.value else null
                StatsBar(c.store, chatId, onOpen = { nav.navigate("server") { launchSingleTop = true } })
                Box(Modifier.weight(1f)) { Screens(c, nav, chats, banner) }
            }
        }
    }
}

/** What the sidebar's rows and menus do. */
private fun sidebarActions(c: Container, chats: ChatNav, window: DeskWindow, scope: kotlinx.coroutines.CoroutineScope) = SidebarActions(
    go = { window.over = false; chats.go(it) },
    open = { window.over = false; chats.open(it.id) },
    newChat = { window.over = false; chats.go("new") },
    newHere = { s -> window.over = false; scope.launch { newChatLike(c, s) { chats.open(it) } } },
    fork = { s -> window.over = false; scope.launch { forkChat(c, s) { chats.open(it) } } },
    rename = { s, title -> scope.launch { runCatching { c.store.rename(s.id, title) } } },
    delete = { s -> scope.launch { runCatching { c.store.delete(s.id) } } },
)

/** Another chat in this one's folder, on the engine this one runs on. */
private suspend fun newChatLike(c: Container, s: me.jagajaga.persist.data.SessionInfo, open: (String) -> Unit) {
    runCatching { c.store.createSession(s.cwd, s.cwd.trimEnd('/').substringAfterLast('/') + "-", Engines.of(s).takeIf { it != Engines.CLAUDE }) }
        .onSuccess { open(it.id) }
        .onFailure { c.platform.toast("Couldn't start a chat: ${it.message}", long = true) }
}

private suspend fun forkChat(c: Container, s: me.jagajaga.persist.data.SessionInfo, open: (String) -> Unit) {
    runCatching { c.store.fork(s.id) }
        .onSuccess { open(it.id) }
        .onFailure { c.platform.toast("Couldn't fork: ${it.message}", long = true) }
}

/** Every screen, and the way between them. */
@Composable
private fun Screens(c: Container, nav: NavHostController, chats: ChatNav, banner: @Composable () -> Unit) {
    // On a desktop a screen is simply there, as a tab is; a phone fades between them.
    val still = Form.desktop
        NavHost(
            nav,
            startDestination = "main",
            enterTransition = { if (still) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(700)) },
            exitTransition = { if (still) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(700)) },
        ) {
            composable("server") {
                Column(Modifier.fillMaxSize()) {
                    ScreenTitle("Server", back = { nav.popBackStack() }, deep = false)
                    StatsScreen(c.store, onAccounts = { nav.navigate("settings") })
                }
            }
            if (Form.desktop) {
                composable("feed") {
                    val feed by c.store.feed.collectAsState()
                    Column(Modifier.fillMaxSize()) {
                        var mainOnly by rememberSaveable { mutableStateOf(false) }
                        ScreenTitle("Feed", back = null, action = { MainOnlyButton(mainOnly) { mainOnly = !mainOnly } })
                        FeedScreen(c.store, feed, mainOnly) { id -> openFromFeed(c, chats, id) }
                    }
                }
                composable("files") {
                    // The title is the list's, so that a file opened from it has the top to itself.
                    FilesScreen(c.store, startPath = homeGuess(c), title = { ScreenTitle("Files", back = null) })
                }
            }
            composable("move/{id}") { entry ->
                val id = entry.arguments?.getString("id") ?: return@composable
                MoveChat(c, id, nav)
            }
            composable(
                "view?path={path}&line={line}",
                arguments = listOf(
                    navArgument("path") { type = NavType.StringType },
                    navArgument("line") { type = NavType.IntType; defaultValue = 0 },
                ),
            ) { entry ->
                ViewerScreen(c, entry.arguments?.getString("path") ?: "/", line = entry.arguments?.getInt("line")?.takeIf { it > 0 }) { nav.popBackStack() }
            }
            composable("main") { if (Form.desktop) OpenChat(c, nav, chats) else MainTabs(c, nav, banner) }
            composable("chat/{id}") { entry ->
                val id = entry.arguments?.getString("id") ?: return@composable
                ChatPager(c.store, id, onShown = { entry.savedStateHandle["shownChat"] = it }, onBack = { nav.popBackStack() }, onMove = { sid -> nav.navigate("move/$sid") }, banner = banner)
            }
            composable("new") { NewChat(c, nav) }
            composable("login") {
                c.platform.LoginScreen(c.settings.baseUrl) {
                    c.gateway.reconnectNow()
                    // What waited for the sign-in goes now, not at the next retry.
                    c.store.sendNow()
                    nav.popBackStack()
                }
            }
            composable("settings") { SettingsScreen(c, nav) }
            composable("import") { ImportScreen(c, nav) }
        }
}

/** What was tapped in the feed is a message, so the chat and not its tasks. */
private fun openFromFeed(c: Container, chats: ChatNav, id: String) {
    c.store.boards.showTasks(id, false)
    chats.open(id)
}

private enum class Tab(val label: String) { Chats("Chats"), Feed("Feed"), Files("Files"), Server("Server") }

/** A desktop window beside its sidebar: the chat that is open, if one is. */
@Composable
private fun OpenChat(c: Container, nav: NavHostController, chats: ChatNav) {
    val selected = chats.selected ?: return NoChatOpen()
    // Keyed: a chat opened from the sidebar is a new pager, starting at that chat.
    androidx.compose.runtime.key(chats.opened) {
        val start = remember { selected }
        ChatPager(
            c.store,
            start,
            onBack = { chats.selected = null },
            onMove = { sid -> nav.navigate("move/$sid") },
            onShown = { if (chats.selected != null) chats.selected = it },
            onTabs = { chats.tabs = it },
            banner = {},
        )
    }
}

/** Before a chat is picked. */
@Composable
private fun NoChatOpen() {
    Column(Modifier.fillMaxSize().background(Palette.page)) {
        PaneBar {}
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("No chat open", style = Type.title.copy(color = Palette.muted))
                Text("Pick one from the sidebar, or start a new one.", style = Type.small.copy(color = Palette.faint))
            }
        }
    }
}

@Composable
private fun MainTabs(c: Container, nav: NavHostController, banner: @Composable () -> Unit) {
    val chats = LocalChats.current
    var mainOnly by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    val tab = Tab.entries[index]
    val scope = rememberCoroutineScope()
    val settings: @Composable () -> Unit = { RoundButton(Icons.Rounded.Settings, "Settings") { nav.navigate("settings") } }
    val bar: @Composable (Modifier) -> Unit = { modifier -> PhoneNav(tab, { index = it.ordinal }, onNew = { nav.navigate("new") }, modifier) }
    // The feed has its message box at the bottom, so the bar stands under it; the lists run on behind the bar.
    if (tab == Tab.Feed) {
        val feed by c.store.feed.collectAsState()
        // Typing needs the room, and nobody changes place with the keyboard up.
        val typing = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
        Column(Modifier.fillMaxSize().background(Palette.page)) {
            PlaceTitle("Feed") {
                MainOnlyButton(mainOnly) { mainOnly = !mainOnly }
                settings()
            }
            banner()
            Box(Modifier.weight(1f)) { FeedScreen(c.store, feed, mainOnly) { id -> openFromFeed(c, chats, id) } }
            if (!typing) bar(Modifier)
        }
        return
    }
    Box(Modifier.fillMaxSize().background(Palette.page)) {
        when (tab) {
            Tab.Chats -> ChatListScreen(
                c.store,
                onOpen = { chats.open(it.id) },
                onAnswer = {
                    c.store.boards.showTasks(it.id, true)
                    chats.open(it.id)
                },
                onImport = { nav.navigate("import") },
                onSettings = { nav.navigate("settings") },
                onRename = { s, title -> scope.launch { runCatching { c.store.rename(s.id, title) } } },
                onDelete = { s -> scope.launch { runCatching { c.store.delete(s.id) } } },
                onNewHere = { s -> scope.launch { newChatLike(c, s) { chats.open(it) } } },
                onFork = { s -> scope.launch { forkChat(c, s) { chats.open(it) } } },
                banner = banner,
            )
            Tab.Files -> FilesScreen(c.store, startPath = homeGuess(c), title = { PlaceTitle("Files") { settings() }; banner() })
            else -> StatsScreen(c.store, onAccounts = { nav.navigate("settings") }, title = { ServerTitle(c.store, settings); banner() })
        }
        // What runs on behind the bar fades out, so the two never read as one.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(0f to Palette.page.copy(alpha = 0f), 0.6f to Palette.page))) {
            bar(Modifier.padding(top = 14.dp))
        }
    }
}

/** Under the last row of a list, so that it ends above the bar. */
internal val NAV_ROOM = 108.dp

/** The four places, and a new chat from any of them. */
@Composable
private fun PhoneNav(tab: Tab, onTab: (Tab) -> Unit, onNew: () -> Unit, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (Form.oneUi) return@Row OneUiNav(tab, onTab, onNew)
        Row(
            Modifier.weight(1f).height(52.dp).shadow(6.dp, CircleShape).background(Palette.raised, CircleShape).padding(5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (t in Tab.entries) {
                val on = t == tab
                // The chosen one has the width of its name, the others share what is left.
                Row(
                    (if (on) Modifier else Modifier.weight(1f))
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(if (on) Palette.accentSoft else Color.Transparent)
                        .selectable(on, role = Role.Tab) { onTab(t) }
                        .padding(horizontal = if (on) 16.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        tabIcon(t, on),
                        contentDescription = t.label,
                        tint = if (on) Palette.onAccentSoft else Palette.muted,
                        modifier = Modifier.size(23.dp),
                    )
                    if (on) Text(t.label, style = Type.body.copy(fontSize = 14.sp, color = Palette.onAccentSoft, fontWeight = FontWeight.SemiBold), maxLines = 1)
                }
            }
        }
        Box(
            Modifier.size(52.dp).shadow(6.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(Palette.button).clickable(onClick = onNew),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Add, contentDescription = "New chat", tint = Palette.onButton, modifier = Modifier.size(26.dp)) }
    }
}

private fun tabIcon(t: Tab, on: Boolean) = when (t) {
    Tab.Chats -> if (on) Icons.Rounded.Forum else Icons.Outlined.Forum
    Tab.Feed -> if (on) Icons.Rounded.DynamicFeed else Icons.Outlined.DynamicFeed
    Tab.Files -> if (on) Icons.Rounded.Folder else Icons.Outlined.Folder
    Tab.Server -> if (on) Icons.Rounded.Dns else Icons.Outlined.Dns
}

/** The same bar as One UI draws it: every place with its name under it, and a round button. */
@Composable
private fun RowScope.OneUiNav(tab: Tab, onTab: (Tab) -> Unit, onNew: () -> Unit) {
    Row(Modifier.weight(1f).height(56.dp).shadow(6.dp, CircleShape).background(Palette.surface, CircleShape).padding(5.dp)) {
        for (t in Tab.entries) {
            val on = t == tab
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(if (on) Palette.raised else Color.Transparent).selectable(on, role = Role.Tab) { onTab(t) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val ink = if (on) Palette.text else Palette.muted
                Icon(tabIcon(t, on), contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                // In dp, as the bar's height is: larger text would be cut by it.
                val size = with(androidx.compose.ui.platform.LocalDensity.current) { 11.dp.toSp() }
                Text(t.label, style = Type.tiny.copy(color = ink, fontSize = size, lineHeight = size * 1.3f, fontWeight = FontWeight.SemiBold), maxLines = 1)
            }
        }
    }
    Box(Modifier.size(56.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Palette.button).clickable(onClick = onNew), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Add, contentDescription = "New chat", tint = Palette.onButton, modifier = Modifier.size(28.dp))
    }
}

/** The top of one of the places: its name, and what can be done there. */
@Composable
private fun PlaceTitle(title: String, actions: @Composable RowScope.() -> Unit) = PlaceBar({
    Text(title, style = Type.title.copy(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold))
}, actions)

@Composable
private fun PlaceBar(title: @Composable RowScope.() -> Unit, actions: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = PHONE_EDGE, top = 4.dp, bottom = 8.dp).height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        title()
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** The server, with the version of Claude Persist it runs. */
@Composable
private fun ServerTitle(store: me.jagajaga.persist.data.Store, settings: @Composable () -> Unit) {
    var version by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { store.serverVersion()?.let { version = it } }
    if (Form.oneUi) return Box {
        me.jagajaga.persist.ui.BigTitle("Server", androidx.compose.ui.text.buildAnnotatedString {
            val v = version ?: return@buildAnnotatedString
            pushStyle(androidx.compose.ui.text.SpanStyle(color = Palette.ok, fontWeight = FontWeight.SemiBold)); append("Connected"); pop()
            append(" · version $v")
        })
        Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp)) { settings() }
    }
    PlaceBar({
        Text("Server", style = Type.title.copy(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold))
        version?.let {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Palette.ok, modifier = Modifier.size(15.dp))
            Text(it, style = Type.small.copy(color = Palette.ok, fontWeight = FontWeight.SemiBold))
        }
    }) { settings() }
}

/** Where the work lives: the common parent of the chats' folders, else /. */
private fun homeGuess(c: Container): String {
    val cwds = c.store.sessions.value.map { it.cwd }
    if (cwds.isEmpty()) return "/"
    var prefix = cwds.first()
    for (cwd in cwds) while (!cwd.startsWith(prefix)) prefix = prefix.substringBeforeLast('/', "")
    return prefix.trimEnd('/').ifEmpty { "/" }
}

/** A new chat: choose its folder on the server, then name it if you like. */
@Composable
private fun NewChat(c: Container, nav: NavHostController) {
    val chats = LocalChats.current
    var folder by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    // Claude unless another is picked; Gemini and Codex are offered only once signed in on the server.
    var engine by remember { mutableStateOf(Engines.CLAUDE) }
    val gemini by c.store.gemini.collectAsState()
    val geminiAccounts by c.store.geminiAccounts.collectAsState()
    val codex by c.store.codex.collectAsState()
    val codexAccounts by c.store.codexAccounts.collectAsState()
    LaunchedEffect(Unit) { c.store.refreshGemini(); c.store.refreshCodex() }
    val engines = Engines.newChatEngines(Engines.offerGemini(gemini, geminiAccounts), Engines.offerCodex(codex, codexAccounts))
    // A choice that is no longer on offer (signed out meanwhile) starts on Claude, as the server would.
    val startOn = engine.takeIf { it != Engines.CLAUDE && it in engines }
    val scope = rememberCoroutineScope()
    val chosen = folder
    Column(Modifier.fillMaxSize().background(Palette.page)) {
        ScreenTitle(
            if (chosen == null) "New chat: choose its folder" else "New chat",
            back = { if (chosen != null) folder = null else nav.popBackStack() },
            deep = chosen != null,
        )
        // Above both steps, so a folder made and started at once starts on the engine picked.
        EnginePicker(engines, startOn ?: Engines.CLAUDE) { engine = it }
        if (chosen == null) {
            // Named after its folder to start with, as the panel does: "blooper2.0-".
            FilesScreen(
                c.store,
                startPath = homeGuess(c),
                pickFolder = { folder = it; if (title.isBlank()) title = it.trimEnd('/').substringAfterLast('/') + "-" },
                // A folder made for this chat: no second step, the chat starts in it at once.
                startChatIn = { made ->
                    scope.launch {
                        runCatching { c.store.createSession(made, made.trimEnd('/').substringAfterLast('/') + "-", startOn) }
                            .onSuccess { info -> chats.openInstead(info.id) }
                            .onFailure { folder = made; error = it.message }
                    }
                },
            )
        } else {
            var starting by remember { mutableStateOf(false) }
            fun start() {
                // Enter held down, or pressed again while the server answers, must not make a second chat.
                if (starting) return
                starting = true
                scope.launch {
                    runCatching { c.store.createSession(chosen, title, startOn) }
                        .onSuccess { info -> chats.openInstead(info.id) }
                        .onFailure { error = it.message }
                    starting = false
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("In $chosen", style = Type.small)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth().enterConfirms(onEnter = ::start))
                error?.let { Text(it, style = Type.small.copy(color = Palette.error)) }
                Button(
                    onClick = ::start,
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.button, contentColor = Palette.onButton),
                ) { Text("Start chat") }
            }
        }
    }
}

/**
 * "Runs on  Claude  Gemini  Codex": the engines a new chat can start on, the
 * picked one filled. Nothing at all when Claude is the only one.
 */
@Composable
fun EnginePicker(engines: List<String>, picked: String, onPick: (String) -> Unit) {
    if (engines.size < 2) return
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Runs on", style = Type.small)
        for (e in engines) me.jagajaga.persist.ui.Toggle(Engines.name(e), picked == e) { onPick(e) }
    }
}

@Composable
private fun SettingsScreen(c: Container, nav: NavHostController) {
    val scroll = androidx.compose.foundation.rememberScrollState()
    Column(Modifier.fillMaxSize().background(Palette.page)) {
    if (Form.desktop) ScreenTitle("Settings", back = null)
    // Capped so the fields don't stretch across a wide desktop window; a
    // phone is narrower than the cap, so nothing changes there.
    Box(Modifier.weight(1f)) { Box(
        Modifier.fillMaxSize().verticalScroll(scroll),
        contentAlignment = Alignment.TopCenter,
    ) { Column(
        Modifier.widthIn(max = Layout.SETTINGS_MAX_WIDTH).fillMaxWidth()
            .then(if (Form.desktop) Modifier.padding(16.dp) else Modifier.padding(start = PHONE_EDGE, end = PHONE_EDGE, bottom = 24.dp).navigationBarsPadding()),
        verticalArrangement = Arrangement.spacedBy(if (Form.desktop) 12.dp else 8.dp),
    ) {
        if (!Form.desktop) ScreenTitle("Settings", back = { nav.popBackStack() })
        Section(deskGap = 12.dp) {
            me.jagajaga.persist.ui.ServerForm(c, buttonLabel = "Save") {
                c.gateway.reconnectNow()
                nav.popBackStack()
            }
            OutlinedButton(onClick = { nav.navigate("login") }) { Text("Log in again") }
        }
        ThemeSection(c)
        NotifySection(c)
        AccountsSection(c)
        GeminiSection(c)
        CodexSection(c)
        c.platform.ThisMachineSection()
        Section(deskGap = 12.dp) { c.platform.UpdateSection(c) }
        OutlinedButton(onClick = {
            c.platform.logOut()
            c.gateway.reconnectNow()
        }) { Text("Log out") }
    } }
    c.platform.desk?.run { Scrollbar(scroll) }
    } }
}

/**
 * Claude accounts on the server: sign an expired one in again, or make a
 * long-lived token for a bot. Neither switches the account in use, so running
 * chats are not interrupted.
 */
@Composable
private fun AccountsSection(c: Container) {
    val accounts by c.store.accounts.collectAsState()
    LaunchedEffect(Unit) { c.store.refreshOptions() }
    var signIn by remember { mutableStateOf<String?>(null) }
    var token by remember { mutableStateOf<String?>(null) }
    var refreshAfter by remember { mutableStateOf(false) }
    LaunchedEffect(refreshAfter) { if (refreshAfter) { c.store.refreshOptions(); refreshAfter = false } }
    fun nameOf(a: me.jagajaga.persist.data.AccountInfo) = if (a.configDir == null) "default" else a.name
    Section {
        Text("Claude accounts", style = Type.small.copy(fontWeight = FontWeight.SemiBold))
        if (accounts.isEmpty()) Text("Loading…", style = Type.tiny)
        for ((i, a) in accounts.withIndex()) {
            val dead = !a.signedIn || a.loginExpired
            // A little more room between accounts than within one, so each reads as its own.
            Column(Modifier.padding(top = if (i > 0) 8.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.name + if (a.active) " · in use" else "", style = Type.body)
                        a.email?.let { Text(it, style = Type.small.copy(color = Palette.muted), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                        // Its limits: each window's use and when it resets; a used-up one in red.
                        for (line in me.jagajaga.persist.ui.chat.Options.limitLines(a, System.currentTimeMillis())) {
                            Text(
                                "${line.label} ${line.percent}%" + (line.resets?.let { " · $it" } ?: ""),
                                style = Type.tiny.copy(color = if (line.full) Palette.error else Palette.muted),
                            )
                        }
                        Text(
                            when {
                                !a.signedIn -> "Not signed in"
                                a.loginExpired -> "Login expired"
                                else -> "Signed in"
                            },
                            style = Type.tiny.copy(color = if (dead) Palette.error else Palette.muted),
                        )
                    }
                    if (dead) TextButton(onClick = { signIn = nameOf(a) }) { Text("Sign in again") }
                    TextButton(onClick = { token = nameOf(a) }) { Text("Token for a bot") }
                }
                AccountReserve(c.store, a)
            }
        }
        Text("Signing in again or making a token leaves the account in use as it is, so running chats keep going.", style = Type.tiny)
    }
    signIn?.let { name -> me.jagajaga.persist.ui.chat.SignInDialog(c.store, onDone = { signIn = null; refreshAfter = true }, account = name) }
    token?.let { name -> me.jagajaga.persist.ui.chat.SignInDialog(c.store, onDone = { token = null }, account = name, forToken = true) }
}

/**
 * How much of one Claude account's limits to leave unused, so it is not used
 * up to the point of being blocked. The choice shows at once; a refusal from
 * the server puts the old one back and says why.
 */
@Composable
fun AccountReserve(store: me.jagajaga.persist.data.Store, account: me.jagajaga.persist.data.AccountInfo) =
    ReserveRow(account.configDir, account.reservePercent) { store.setAccountReserve(account.configDir, it) }

/** The same row for a Codex account: Codex keeps its own reserve per ChatGPT login. */
@Composable
fun CodexAccountReserve(store: me.jagajaga.persist.data.Store, account: me.jagajaga.persist.data.CodexAccountInfo) =
    ReserveRow(account.configDir, account.reservePercent) { store.setCodexAccountReserve(account.configDir, it) }

/** "Keep in reserve" for the account at [configDir], holding [reservePercent]; [ask] sends a new share to the server. */
@Composable
private fun ReserveRow(configDir: String?, reservePercent: Int, ask: suspend (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val send by androidx.compose.runtime.rememberUpdatedState(ask)
    var asked by remember(configDir) { mutableStateOf<Int?>(null) }
    var error by remember(configDir) { mutableStateOf<String?>(null) }
    val shown = asked ?: reservePercent
    val presets = me.jagajaga.persist.ui.chat.Options.RESERVE_PRESETS
    // Custom is open while chosen, or while the share is one of no preset.
    var customOpen by remember(configDir) { mutableStateOf(false) }
    val custom = customOpen || shown !in presets
    var typed by remember(configDir) { mutableStateOf(if (shown in presets) "" else "$shown") }
    fun save(percent: Int) {
        if (percent == shown) return
        asked = percent
        error = null
        scope.launch {
            runCatching { send(percent) }
                .onFailure { error = "Not saved: ${it.message ?: "the server refused"}" }
            asked = null
        }
    }
    val typedPercent = me.jagajaga.persist.ui.chat.Options.parseReserve(typed)
    fun saveTyped() { typedPercent?.let(::save) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Keep in reserve", style = Type.small.copy(color = Palette.text))
        Segmented(
            options = me.jagajaga.persist.ui.chat.Options.RESERVE_LABELS,
            selected = if (custom) presets.size else presets.indexOf(shown),
            onSelect = { i ->
                if (i < presets.size) {
                    customOpen = false
                    save(presets[i])
                } else {
                    customOpen = true
                    if (shown !in presets) typed = "$shown"
                }
            },
        )
        if (custom) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { v -> typed = v.filter(Char::isDigit).take(2) },
                    singleLine = true,
                    suffix = { Text("%") },
                    placeholder = { Text("1–90") },
                    isError = typed.isNotEmpty() && typedPercent == null,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { saveTyped() }),
                    modifier = Modifier.width(110.dp).testTag("reserve-custom"),
                )
                TextButton(onClick = ::saveTyped, enabled = typedPercent != null && typedPercent != shown) { Text("Save") }
            }
        }
        Text(
            error ?: me.jagajaga.persist.ui.chat.Options.reserveHint(shown),
            style = Type.tiny.copy(color = if (error != null) Palette.error else Palette.muted),
        )
    }
}

/**
 * Gemini, through Antigravity on the server: all known Google accounts, their
 * active marker and quotas, and adding/re-signing into accounts. Falls back
 * gracefully to single-account `geminiStatus` on older servers.
 */
@Composable
private fun GeminiSection(c: Container) {
    val status by c.store.gemini.collectAsState()
    val accounts by c.store.geminiAccounts.collectAsState()
    var signInTarget by remember { mutableStateOf<String?>(null) }
    var addAccount by remember { mutableStateOf(false) }
    var refreshAfter by remember { mutableStateOf(false) }
    LaunchedEffect(refreshAfter) { if (refreshAfter) { c.store.refreshGemini(); refreshAfter = false } }
    val s = status
    if (s == null && accounts.isEmpty()) return
    Section {
        Text("Gemini (Antigravity)", style = Type.small.copy(fontWeight = FontWeight.SemiBold))
        if (accounts.isNotEmpty()) {
            if (s?.installed == false) {
                Text("Antigravity isn't installed on the server", style = Type.tiny.copy(color = Palette.error))
            } else {
                val now = System.currentTimeMillis()
                for (a in accounts) {
                    val dead = !a.signedIn || a.loginExpired
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.name + if (a.active) " · in use" else "", style = Type.body)
                            a.email?.let { Text(it, style = Type.small.copy(color = Palette.muted), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                            for (line in Engines.quotaLines(a, now)) {
                                Text(line.text, style = Type.tiny.copy(color = if (line.empty) Palette.error else Palette.muted))
                            }
                            Text(
                                when {
                                    !a.signedIn -> "Not signed in"
                                    a.loginExpired -> "Login expired"
                                    else -> "Signed in"
                                },
                                style = Type.tiny.copy(color = if (dead) Palette.error else Palette.muted),
                            )
                        }
                        if (dead) {
                            TextButton(onClick = { signInTarget = if (a.configDir == null) "default" else a.name }) {
                                Text(if (!a.signedIn) "Sign in to Gemini" else "Sign in again")
                            }
                        }
                    }
                }
                OutlinedButton(onClick = { addAccount = true }) { Text("Add Google account…") }
            }
        } else if (s != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    s.email?.let { Text(it, style = Type.body, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                    for (line in Engines.quotaLines(s, System.currentTimeMillis())) {
                        Text(line.text, style = Type.tiny.copy(color = if (line.empty) Palette.error else Palette.muted))
                    }
                    Text(
                        when {
                            !s.installed -> "Antigravity isn't installed on the server"
                            s.signedIn -> "Signed in"
                            else -> "Not signed in"
                        },
                        style = Type.tiny.copy(color = if (s.signedIn) Palette.muted else Palette.error),
                    )
                }
                if (s.installed && !s.signedIn) TextButton(onClick = { signInTarget = "default" }) { Text("Sign in to Gemini") }
            }
        }
    }
    signInTarget?.let { target ->
        me.jagajaga.persist.ui.chat.GeminiSignInDialog(c.store, account = target, onDone = { signInTarget = null; refreshAfter = true })
    }
    if (addAccount) {
        me.jagajaga.persist.ui.chat.GeminiSignInDialog(c.store, onDone = { addAccount = false; refreshAfter = true })
    }
}

/**
 * Codex, signed in with ChatGPT: every account with its plan, limits and
 * reserve; adding one or signing one in again by device code; which one new
 * chats use. When the server has Codex but not its binary, a way to install it.
 */
@Composable
fun CodexSection(c: Container) {
    val status by c.store.codex.collectAsState()
    val accounts by c.store.codexAccounts.collectAsState()
    val sessions by c.store.sessions.collectAsState()
    val scope = rememberCoroutineScope()
    var signInTarget by remember { mutableStateOf<String?>(null) }
    var addAccount by remember { mutableStateOf(false) }
    var switchTo by remember { mutableStateOf<me.jagajaga.persist.data.CodexAccountInfo?>(null) }
    var installing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshAfter by remember { mutableStateOf(false) }
    LaunchedEffect(refreshAfter) { if (refreshAfter) { c.store.refreshCodex(); refreshAfter = false } }
    val s = status
    if (s == null && accounts.isEmpty()) return
    fun nameOf(a: me.jagajaga.persist.data.CodexAccountInfo) = if (a.configDir == null) "default" else a.name
    Section {
        Text("Codex (ChatGPT)", style = Type.small.copy(fontWeight = FontWeight.SemiBold))
        if (s?.installed == false) {
            Text("Codex isn't installed on the server", style = Type.tiny.copy(color = Palette.error))
            OutlinedButton(enabled = !installing, onClick = {
                installing = true
                error = null
                scope.launch {
                    runCatching { c.store.installCodex() }
                        .onSuccess { if (!it.installed) error = "It didn't install. The server's log says why." }
                        .onFailure { error = "Not installed: ${it.message ?: "the server refused"}" }
                    installing = false
                }
            }) { Text(if (installing) "Installing…" else "Install Codex") }
        } else {
            val now = System.currentTimeMillis()
            for ((i, a) in accounts.withIndex()) {
                val dead = !a.signedIn || a.loginExpired
                Column(Modifier.padding(top = if (i > 0) 8.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.name + if (a.active) " · in use" else "", style = Type.body)
                            Engines.codexAccountDetail(a)?.let {
                                Text(it, style = Type.small.copy(color = Palette.muted), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            // Its limits, worded as Claude's: each window's use and when it resets; a used-up one in red.
                            for (line in Engines.codexLimitLines(a, now)) {
                                Text(
                                    "${line.label} ${line.percent}%" + (line.resets?.let { " · $it" } ?: ""),
                                    style = Type.tiny.copy(color = if (line.full) Palette.error else Palette.muted),
                                )
                            }
                            Text(
                                when {
                                    !a.signedIn -> "Not signed in"
                                    a.loginExpired -> "Login expired"
                                    else -> "Signed in"
                                },
                                style = Type.tiny.copy(color = if (dead) Palette.error else Palette.muted),
                            )
                        }
                        when {
                            dead -> TextButton(onClick = { signInTarget = nameOf(a) }) { Text(if (!a.signedIn) "Sign in" else "Sign in again") }
                            !a.active -> TextButton(onClick = { switchTo = a }) { Text("Use this one") }
                        }
                    }
                    if (!dead) CodexAccountReserve(c.store, a)
                }
            }
            // A server that answers Codex's status but lists no accounts: its one login, as the status tells it.
            if (accounts.isEmpty() && s != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        listOfNotNull(s.email, Engines.codexPlan(s.plan)).takeIf { it.isNotEmpty() }?.let {
                            Text(it.joinToString(" · "), style = Type.body, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        for (line in Engines.codexLimitLines(s.limits, now)) {
                            Text(
                                "${line.label} ${line.percent}%" + (line.resets?.let { " · $it" } ?: ""),
                                style = Type.tiny.copy(color = if (line.full) Palette.error else Palette.muted),
                            )
                        }
                        Text(if (s.signedIn) "Signed in" else "Not signed in", style = Type.tiny.copy(color = if (s.signedIn) Palette.muted else Palette.error))
                    }
                    if (!s.signedIn) TextButton(onClick = { signInTarget = "default" }) { Text("Sign in to Codex") }
                }
            }
            OutlinedButton(onClick = { addAccount = true }) { Text("Add ChatGPT account…") }
        }
        error?.let { Text(it, style = Type.tiny.copy(color = Palette.error)) }
    }
    signInTarget?.let { target ->
        me.jagajaga.persist.ui.chat.CodexSignInDialog(c.store, account = target, onDone = { signInTarget = null; refreshAfter = true })
    }
    if (addAccount) {
        me.jagajaga.persist.ui.chat.CodexSignInDialog(c.store, onDone = { addAccount = false; refreshAfter = true })
    }
    switchTo?.let { target ->
        me.jagajaga.persist.ui.chat.AccountSwitchDialog(
            targetName = target.name,
            perChat = false,
            isCurrentChatAccount = false,
            sessionWorking = false,
            busyCount = sessions.count { it.working && Engines.isCodex(it) },
            onSwitchAll = {
                switchTo = null
                scope.launch { runCatching { c.store.setCodexAccount(target.configDir) }.onFailure { error = "Not switched: ${it.message ?: "the server refused"}" } }
            },
            onSwitchThisChat = {},
            onDismiss = { switchTo = null },
        )
    }
}

/**
 * Two switches: when a chat needs you (a permission like "Allow Bash?", or a
 * question), and when a turn finishes. They arrive through Google when the
 * server sends them that way, and over a background connection otherwise.
 */
@Composable
private fun NotifySection(c: Container) {
    var needsMe by remember { mutableStateOf(c.settings.notifyNeedsMe) }
    var done by remember { mutableStateOf(c.settings.notifyDone) }
    fun apply() {
        c.settings.notifyNeedsMe = needsMe
        c.settings.notifyDone = done
        c.platform.followNotifications()
        c.pushPreferencesChanged()
    }
    // Asked for once, the first time either switch goes on.
    val askPermission = c.platform.rememberNotifyPermission()
    fun switch(want: Boolean, set: (Boolean) -> Unit) {
        if (want) {
            askPermission { granted -> set(granted); apply() }
        } else {
            set(want)
            apply()
        }
    }
    Section {
        Text("Notifications", style = Type.small.copy(fontWeight = FontWeight.SemiBold))
        NotifyRow("When a chat needs me", "A permission to allow (\"Allow Bash?\") or a question to answer", needsMe) { want -> switch(want) { needsMe = it } }
        NotifyRow("When a turn finishes", "With the first line of what it did", done) { want -> switch(want) { done = it } }
        if (needsMe || done) {
            Text(
                c.platform.notifyExplanation(c.settings.pushActive),
                style = Type.tiny,
            )
        }
    }
}

/** Light or dark: every screen repaints at once. */
@Composable
private fun ThemeSection(c: Container) {
    Section(deskGap = 2.dp) {
        if (!Form.desktop) {
            Text("Look", style = Type.small.copy(fontWeight = FontWeight.SemiBold))
            me.jagajaga.persist.ui.Segmented(me.jagajaga.persist.ui.Look.entries.map { it.label }, Form.look.ordinal, {
                Form.look = me.jagajaga.persist.ui.Look.entries[it]
                c.settings.look = Form.look.id
            }, Modifier.padding(bottom = 4.dp))
        }
        Text("Theme", style = Type.small.copy(fontWeight = FontWeight.SemiBold))
        for (choice in ThemeChoice.entries) {
            val selected = Palette.theme == choice
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        c.settings.theme = choice.id
                        Palette.theme = choice
                    }
                    .semantics { this.selected = selected },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.RadioButton(selected = selected, onClick = null, modifier = (if (Form.desktop) Modifier.scale(0.8f).padding(end = 6.dp, top = 2.dp, bottom = 2.dp) else Modifier.padding(end = 10.dp, top = 6.dp, bottom = 6.dp)))
                Text(choice.label, style = Type.body)
            }
        }
    }
}

@Composable
private fun NotifyRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).then(if (Form.desktop) Modifier else Modifier.padding(end = 12.dp))) {
            Text(title, style = Type.body)
            Text(detail, style = Type.tiny)
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}

/** Bring an existing Claude Code conversation on the server in as a chat, as the panel's Import does. */
@Composable
private fun ImportScreen(c: Container, nav: NavHostController) {
    val chats = LocalChats.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<me.jagajaga.persist.data.ClaudeSessionCandidate>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { c.store.claudeSessions() }.onSuccess { list = it.sortedByDescending { s -> s.mtimeMs } }.onFailure { error = it.message }
    }
    Column(Modifier.fillMaxSize().background(Palette.page)) {
        ScreenTitle("Import a Claude Code session", back = { nav.popBackStack() }, deep = false)
        error?.let { Text(it, style = Type.small.copy(color = Palette.error), modifier = Modifier.padding(16.dp)) }
        val items = list
        if (items == null && error == null) Text("Looking…", style = Type.small, modifier = Modifier.padding(16.dp))
        if (items != null && items.isEmpty()) Text("No Claude Code sessions on the server", style = Type.small, modifier = Modifier.padding(16.dp))
        val phone = !Form.desktop
        androidx.compose.foundation.lazy.LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = if (phone) PHONE_EDGE else 0.dp, vertical = if (phone) 4.dp else 0.dp)) {
            items(items.orEmpty().size) { i ->
                val s = items!![i]
                Column(
                    Modifier
                        .then(if (phone) Modifier.groupRow(i, items.size) else Modifier)
                        .fillMaxWidth()
                        .background(Palette.surface)
                        .clickable(enabled = !busy) {
                            busy = true
                            scope.launch {
                                runCatching { c.store.importClaudeSession(s.file) }
                                    .onSuccess { info -> chats.openInstead(info.id) }
                                    .onFailure { error = it.message }
                                busy = false
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(s.title.ifBlank { s.sdkSessionId }, style = Type.body, maxLines = 2)
                    Text("${me.jagajaga.persist.ui.ago(s.mtimeMs.toLong())} · ${s.cwd}", style = Type.tiny, maxLines = 1)
                }
                if (!phone) androidx.compose.material3.HorizontalDivider(color = Palette.border)
            }
        }
    }
}

/** Pick a new folder for a chat; its next turn runs there, conversation intact. */
@Composable
private fun MoveChat(c: Container, sessionId: String, nav: NavHostController) {
    val sessions by c.store.sessions.collectAsState()
    val session = sessions.firstOrNull { it.id == sessionId }
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(Palette.page)) {
        ScreenTitle("Move chat to another folder", back = { nav.popBackStack() }, detail = "Now in ${session?.cwd ?: "…"}")
        error?.let { Text(it, style = Type.small.copy(color = Palette.error), modifier = Modifier.padding(horizontal = 16.dp)) }
        FilesScreen(c.store, startPath = session?.cwd ?: homeGuess(c), pickFolder = { target = it })
    }
    target?.let { to ->
        me.jagajaga.persist.ui.AlertDialog(
            onDismissRequest = { target = null },
            title = { Text("Move this chat?") },
            text = { Text("The next message runs in $to, with the whole conversation so far.", style = Type.body) },
            confirmButton = {
                me.jagajaga.persist.ui.TextButton(onClick = {
                    target = null
                    scope.launch {
                        runCatching { c.store.setSessionCwd(sessionId, to) }
                            .onSuccess { nav.popBackStack() }
                            .onFailure { error = it.message }
                    }
                }) { Text("Move") }
            },
            dismissButton = { me.jagajaga.persist.ui.TextButton(onClick = { target = null }) { Text("Cancel") } },
        )
    }
}
