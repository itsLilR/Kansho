package dev.lilrajoo.kansho.browser

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.lilrajoo.kansho.adblock.AdblockManager
import dev.lilrajoo.kansho.i18n.KSR
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoView
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.foundation.lazy.grid.items as gridItems

// KANSHO -->
/** Browser pages that outlive the screen showing them. */
object BrowserHolder {
    val tabs = androidx.compose.runtime.mutableStateListOf<BrowserTab>()
    var current by mutableStateOf<BrowserTab?>(null)
    var blockedPopup by mutableStateOf<Pair<BrowserTab, String>?>(null)
    var fullscreen by mutableStateOf(false)
    // KANSHO -->
    /** Closes every private tab (their cookies and storage go with them). */
    fun closePrivate() {
        val gone = tabs.filter { it.private }
        if (gone.isEmpty()) return
        gone.forEach {
            it.close()
            tabs.remove(it)
        }
        if (current?.private == true || current !in tabs) current = tabs.lastOrNull()
    }
    // <-- KANSHO
    var privateUnlocked by mutableStateOf(false)
    var nextId = 1L

    // KANSHO -->
    /** Set once the tabs saved before the app was killed have been brought back (or skipped). */
    var tabsRestored = false
    // <-- KANSHO
    var lastKey = 0L

    /** A page another screen wants shown (e.g. a website source in Live view); the Browser tab opens it. */
    var openRequest by mutableStateOf<Pair<Long, String>?>(null)
    fun open(url: String) {
        openRequest = System.nanoTime() to url
    }
}
// <-- KANSHO

// KANSHO -->
private const val MAX_RESTORED_TABS = 6
// <-- KANSHO

private enum class Panel { None, Tabs, Settings, Bookmarks, History, SiteSettings }

/** The browser destination: tabs, address bar, page, toolbar and menu. [onExit] leaves the browser. */
@Composable
fun BrowserContent(onExit: () -> Unit, startUrl: String? = null, teach: Boolean = false, applyInsets: Boolean = true, persistent: Boolean = false, openKey: Long = 0L) {
    val context = LocalContext.current
    val activity = context as? Activity
    KanshoBrowser.runtime(context)

    // KANSHO -->
    // Open pages live in a process-wide holder so the Browser tab keeps them when you switch tabs.
    val h = BrowserHolder
    var fullscreen by h::fullscreen
    val tabs = h.tabs
    var current by h::current
    var blockedPopup by h::blockedPopup
    var cloudflareUrl by remember { mutableStateOf<String?>(null) }
    var panel by remember { mutableStateOf(Panel.None) }
    var menu by remember { mutableStateOf(false) }

    // KANSHO --> a null url opens a blank page (the address bar is focused for typing)
    fun newTab(url: String?, select: Boolean = true, private: Boolean = false) {
        val tab = BrowserTab(context, h.nextId++, { t, uri -> h.blockedPopup = t to uri }, { h.fullscreen = it }, private)
        tabs.add(tab)
        if (select) current = tab
        if (url != null) tab.load(url)
    }
    // <-- KANSHO

    LaunchedEffect(tabs.isEmpty()) {
        if (tabs.isEmpty()) {
            if (openKey != 0L) h.lastKey = openKey
            // KANSHO -->
            val saved = if (startUrl == null && !h.tabsRestored) KanshoBrowser.store.openTabs.take(MAX_RESTORED_TABS) else emptyList()
            val selected = KanshoBrowser.store.selectedTab
            h.tabsRestored = true
            if (saved.isEmpty()) {
                newTab(startUrl)
            } else {
                saved.forEach { newTab(it, select = false) }
                current = tabs.getOrNull(selected) ?: tabs.last()
            }
            // <-- KANSHO
        }
    }
    // KANSHO -->
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow {
            val normal = tabs.filter { !it.private }
                .map { it to it.url.ifEmpty { it.requested } }
                .filter { it.second.startsWith("http") }
            normal.map { it.second } to normal.indexOfFirst { it.first === current }.coerceAtLeast(0)
        }.collect { (urls, selected) -> if (h.tabsRestored) KanshoBrowser.store.saveTabs(urls, selected) }
    }
    // <-- KANSHO
    // Opening a specific page from elsewhere (e.g. a website source in Live view) uses a new tab.
    LaunchedEffect(openKey) {
        if (openKey != 0L && startUrl != null && h.lastKey != openKey) {
            h.lastKey = openKey
            if (tabs.isNotEmpty()) newTab(startUrl)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!persistent) {
                tabs.forEach { it.close() }
                tabs.clear()
                h.current = null
            }
        }
    }
    // <-- KANSHO
    LaunchedEffect(Unit) { KanshoBrowser.cloudflare.collect { cloudflareUrl = it } }

    // Immersive mode while a video is fullscreen
    LaunchedEffect(fullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars()) }
        }
    }

    val tab = current
    // KANSHO -->
    // Keep private tabs out of the Recents screenshot while any is open.
    val anyPrivate = tabs.any { it.private }
    DisposableEffect(anyPrivate) {
        val window = activity?.window
        val had = window != null && (window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (anyPrivate) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!had) window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val addr = remember(tab?.id) { AddrState() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var findOpen by remember { mutableStateOf(false) }
    // <-- KANSHO
    BackHandler {
        when {
            addr.focused -> focusManager.clearFocus()
            findOpen -> {
                findOpen = false
                tab?.session?.finder?.clear()
            }
            fullscreen -> tab?.session?.exitFullScreen()
            panel != Panel.None -> panel = Panel.None
            tab?.canGoBack == true -> tab.session.goBack()
            tabs.size > 1 -> {
                tab?.close()
                tabs.remove(tab)
                current = tabs.last()
            }
            else -> onExit()
        }
    }

    // KANSHO -->
    // Edge-to-edge: keep the bars out from under the status bar, camera cutout and navigation bar (not while fullscreen video).
    val insets = if (applyInsets && !fullscreen) {
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
    } else {
        Modifier
    }
    // <-- KANSHO
    Column(Modifier.fillMaxSize().then(insets)) {
        if (!fullscreen && tab != null) {
            // KANSHO -->
            androidx.compose.animation.AnimatedVisibility(visible = !tab.barsHidden || addr.focused || tab.url.isEmpty()) {
                BrowserTopBar(tabs.size, tab, addr, onTabs = { panel = Panel.Tabs }, onMenu = { menu = true })
            }
            // <-- KANSHO
            Box(Modifier.fillMaxWidth().wrapContentSize(androidx.compose.ui.Alignment.TopEnd)) {
                // KANSHO -->
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, offset = androidx.compose.ui.unit.DpOffset((-8).dp, 6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconButton(onClick = {
                            menu = false
                            tab.session.goBack()
                        }, enabled = tab.canGoBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(KSR.strings.browser_back)) }
                        IconButton(onClick = {
                            menu = false
                            tab.session.goForward()
                        }, enabled = tab.canGoForward) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(KSR.strings.browser_forward)) }
                        IconButton(onClick = {
                            menu = false
                            if (tab.loading) tab.session.stop() else tab.session.reload()
                        }) { Icon(if (tab.loading) Icons.Outlined.Close else Icons.Outlined.Refresh, stringResource(KSR.strings.browser_refresh)) }
                        var bookmarked by remember(tab.url, menu) { mutableStateOf(KanshoBrowser.store.isBookmarked(tab.url)) }
                        IconButton(onClick = {
                            KanshoBrowser.store.toggleBookmark(tab.url, tab.title)
                            bookmarked = KanshoBrowser.store.isBookmarked(tab.url)
                        }) { Icon(if (bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, stringResource(KSR.strings.browser_bookmark)) }
                    }
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_new_tab)) }, onClick = {
                        menu = false
                        newTab(null)
                    })
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_new_private_tab)) }, onClick = {
                        menu = false
                        newTab(null, private = true)
                    })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_tabs_menu)) }, onClick = {
                        menu = false
                        panel = Panel.Tabs
                    })
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_bookmarks)) }, onClick = {
                        menu = false
                        panel = Panel.Bookmarks
                    })
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_history)) }, onClick = {
                        menu = false
                        panel = Panel.History
                    })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_share)) }, onClick = {
                        menu = false
                        shareText(context, tab.url)
                    })
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_find_in_page)) }, onClick = {
                        menu = false
                        findOpen = true
                    })
                    DropdownMenuItem(text = { Text(if (tab.desktop) stringResource(KSR.strings.browser_mobile_site) else stringResource(KSR.strings.browser_desktop_site)) }, onClick = {
                        menu = false
                        tab.toggleDesktop()
                    })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_add_this_site_to_kansh)) }, onClick = {
                        menu = false
                        KanshoBrowser.host?.addSiteFromPage(tab.url)
                    })
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_add_to_library)) }, onClick = {
                        menu = false
                        KanshoBrowser.host?.saveToLibrary(tab.url, tab.title)
                    })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_settings)) }, onClick = {
                        menu = false
                        panel = Panel.Settings
                    })
                }
                // <-- KANSHO
            }
            // KANSHO -->
            TeachBanner(onDone = { picks ->
                KanshoBrowser.host?.teachDone(Teach.state.value?.startUrl ?: tab.url, picks)
                onExit()
            })
            // <-- KANSHO
            if (tab.loading) LinearProgressIndicator(progress = { tab.progress / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp), drawStopIndicator = {})
            Banners(tab, blockedPopup, cloudflareUrl, onDismissPopup = { blockedPopup = null }, onAllowOnce = { (t, uri) ->
                t.session.loadUri(uri)
                blockedPopup = null
            }, onAllowAlways = { (t, uri) ->
                KanshoBrowser.popupPolicy.allowAlways(t.host)
                t.session.loadUri(uri)
                blockedPopup = null
            }, onDismissCloudflare = { cloudflareUrl = null })
        }

        Box(Modifier.weight(1f)) {
            if (tab != null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { GeckoView(it) },
                    update = { view -> if (view.session !== tab.session) view.setSession(tab.session) },
                    // KANSHO -->
                    onRelease = { view -> view.releaseSession() },
                    // <-- KANSHO
                )
            }
            // KANSHO -->
            if (tab != null && panel == Panel.None) MediaChip(tab, Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
            // KANSHO -->
            LearnedSnackbar(Modifier.align(androidx.compose.ui.Alignment.TopCenter))
            // <-- KANSHO
            // <-- KANSHO
            when (panel) {
                // KANSHO -->
                Panel.Tabs -> TabSwitcher(
                    tabs,
                    tab,
                    onSelect = {
                        current = it
                        panel = Panel.None
                    },
                    onClose = { t ->
                        t.close()
                        tabs.remove(t)
                        if (tabs.isEmpty()) {
                            panel = Panel.None
                            onExit()
                        } else if (current == t) {
                            current = tabs.last()
                        }
                    },
                    onNew = {
                        newTab(null)
                        panel = Panel.None
                    },
                    onNewPrivate = {
                        newTab(null, private = true)
                        panel = Panel.None
                    },
                    onDismiss = { panel = Panel.None },
                )
                Panel.Settings -> BrowserSettingsDialog(
                    onDismiss = { panel = Panel.None },
                    onSiteSettings = { panel = Panel.SiteSettings },
                    onDownloads = { context.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                    onExternal = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(tab?.url.orEmpty())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                    onUblock = {
                        panel = Panel.None
                        val page = AdblockManager.extension?.metaData?.optionsPageUrl
                        if (page != null) newTab(page) else android.widget.Toast.makeText(context, context.getString(KSR.strings.browser_ublock_not_ready.resourceId), android.widget.Toast.LENGTH_SHORT).show()
                    },
                )
                // <-- KANSHO
                Panel.Bookmarks -> ListPanel(
                    stringResource(KSR.strings.browser_bookmarks),
                    KanshoBrowser.store.bookmarks.map { it.title to it.url },
                    onPick = {
                        tab?.load(it)
                        panel = Panel.None
                    },
                    onClose = { panel = Panel.None },
                )
                Panel.History -> ListPanel(
                    stringResource(KSR.strings.browser_history),
                    KanshoBrowser.store.history.map { it.title.ifBlank { it.url } to it.url },
                    onPick = {
                        tab?.load(it)
                        panel = Panel.None
                    },
                    onClose = { panel = Panel.None },
                    onClear = {
                        KanshoBrowser.store.clearHistory()
                        panel = Panel.None
                    },
                )
                Panel.SiteSettings -> if (tab != null) SiteSettingsDialog(tab) { panel = Panel.None }
                Panel.None -> {}
            }
            // KANSHO -->
            if (tab != null && tab.private && KanshoBrowser.store.lockPrivateTabs && !h.privateUnlocked) {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                Column(
                    Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF1C1C22)).clickable(enabled = false) {},
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(48.dp), tint = androidx.compose.ui.graphics.Color(0xFFE6E6EC))
                    Text(stringResource(KSR.strings.browser_private_tabs_are_locked), color = androidx.compose.ui.graphics.Color(0xFFE6E6EC), modifier = Modifier.padding(16.dp))
                    androidx.compose.material3.Button(onClick = {
                        val a = activity ?: return@Button
                        scope.launch { if (KanshoBrowser.host?.authenticate(a, "Private tabs") == true) h.privateUnlocked = true }
                    }) { Text(stringResource(KSR.strings.browser_unlock)) }
                }
            }
            if (tab != null && addr.focused && addr.field.text.isNotBlank()) {
                Suggestions(
                    addr.field.text,
                    onPick = {
                        focusManager.clearFocus()
                        tab.load(it)
                    },
                    onFill = { addr.field = androidx.compose.ui.text.input.TextFieldValue(it, androidx.compose.ui.text.TextRange(it.length)) },
                )
            }
            if (tab != null && !addr.focused) ProgressCard(tab, Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
            val ce = tab?.contextElement
            if (tab != null && ce != null) {
                ContextMenuDialog(ce, tab, onNewTab = { newTab(it) }, onBackgroundTab = { newTab(it, select = false) }) { tab.contextElement = null }
            }
            // <-- KANSHO
        }

        // KANSHO -->
        if (!fullscreen && tab != null && findOpen) {
            FindBar(tab) {
                findOpen = false
                tab.session.finder.clear()
            }
        }
        // <-- KANSHO
    }
}

// KANSHO -->
/** Teach-mode controls: which tap is wanted now, what was captured, and Next / Skip / Cancel. */
@Composable
private fun TeachBanner(onDone: (TeachPicks) -> Unit) {
    val state by Teach.state.collectAsState()
    val s = state ?: return
    val what = when (s.step) {
        TeachStep.SHOW -> stringResource(KSR.strings.teach_pick_show)
        TeachStep.EPISODE -> stringResource(KSR.strings.teach_pick_episode)
        TeachStep.VIDEO -> stringResource(KSR.strings.teach_pick_video)
    }
    val whilePaused = when (s.step) {
        TeachStep.SHOW -> stringResource(KSR.strings.teach_paused_show)
        TeachStep.EPISODE -> stringResource(KSR.strings.teach_paused_episode)
        TeachStep.VIDEO -> stringResource(KSR.strings.teach_paused_video)
    }
    Card(Modifier.fillMaxWidth().padding(8.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(stringResource(KSR.strings.browser_teach_step, s.step.ordinal + 1), style = MaterialTheme.typography.labelLarge)
            Text(if (s.paused) whilePaused else what)
            s.currentPick?.let { Text(stringResource(KSR.strings.browser_got_it, it.count) + (if (it.sample.isNotBlank()) " (\"${it.sample}\")" else ""), style = MaterialTheme.typography.bodySmall) }
            Row {
                TextButton(onClick = { Teach.setPaused(!s.paused) }) { Text(if (s.paused) stringResource(KSR.strings.browser_resume_picking) else stringResource(KSR.strings.browser_browse_pause_picking)) }
                TextButton(onClick = { Teach.next()?.let(onDone) }, enabled = s.currentPick != null) {
                    Text(if (s.step == TeachStep.VIDEO) stringResource(KSR.strings.browser_finish) else stringResource(KSR.strings.browser_next))
                }
            }
            Row {
                if (s.step != TeachStep.SHOW) TextButton(onClick = { Teach.next()?.let(onDone) }) { Text(stringResource(KSR.strings.browser_skip)) }
                if (s.step != TeachStep.VIDEO && s.picks.isNotEmpty()) TextButton(onClick = { Teach.finishNow()?.let(onDone) }) { Text(stringResource(KSR.strings.browser_finish_now)) }
                TextButton(onClick = { Teach.cancel() }) { Text(stringResource(KSR.strings.browser_cancel)) }
            }
        }
    }
}
// <-- KANSHO

// KANSHO -->
/** The address bar's editing state, shared with the suggestions list. */
private class AddrState {
    var focused by mutableStateOf(false)
    var field by mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(""))
}

private fun shareText(context: android.content.Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun copyText(context: android.content.Context, text: String) {
    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText("link", text))
}

/** One slim top bar: [address pill] [tab count] [menu]. Focused: the full URL, selected. Unfocused: the domain. */
@Composable
private fun BrowserTopBar(
    tabCount: Int,
    tab: BrowserTab,
    addr: AddrState,
    onTabs: () -> Unit,
    onMenu: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val fg = if (tab.private) androidx.compose.ui.graphics.Color(0xFFE6E6EC) else cs.onSurface
    val fgDim = if (tab.private) androidx.compose.ui.graphics.Color(0xFFB4B4C0) else cs.onSurfaceVariant
    val pill = if (tab.private) androidx.compose.ui.graphics.Color(0xFF45454F) else cs.surfaceContainerHigh
    val domain = remember(tab.url) { tab.host.removePrefix("www.").ifBlank { tab.url } }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val requester = remember { FocusRequester() }
    // A blank page wants typing: focus the bar. A page still on its way has no address yet either.
    LaunchedEffect(tab.id, tab.url.isEmpty()) {
        if (tab.url.isEmpty() && tab.requested.isEmpty()) runCatching { requester.requestFocus() }
    }
    Row(
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().background(if (tab.private) androidx.compose.ui.graphics.Color(0xFF1C1C22) else androidx.compose.ui.graphics.Color.Transparent).padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
    ) {
        // KANSHO: the tap that focuses the bar moves the cursor afterwards; select the whole address again, like Chrome
        androidx.compose.runtime.LaunchedEffect(addr.focused) {
            if (addr.focused) {
                kotlinx.coroutines.delay(60)
                addr.field = addr.field.copy(selection = androidx.compose.ui.text.TextRange(0, addr.field.text.length))
            }
        }
        androidx.compose.foundation.text.BasicTextField(
            value = if (addr.focused) addr.field else androidx.compose.ui.text.input.TextFieldValue(domain),
            onValueChange = { if (addr.focused) addr.field = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = fg),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(cs.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri),
            keyboardActions = KeyboardActions(onGo = {
                tab.load(addr.field.text)
                focusManager.clearFocus()
            }),
            modifier = Modifier
                .weight(1f)
                .height(42.dp)
                .focusRequester(requester)
                .onFocusChanged {
                    if (it.isFocused && !addr.focused) {
                        addr.field = androidx.compose.ui.text.input.TextFieldValue(tab.url, androidx.compose.ui.text.TextRange(0, tab.url.length))
                    }
                    addr.focused = it.isFocused
                },
            decorationBox = { inner ->
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .background(pill, androidx.compose.foundation.shape.RoundedCornerShape(50))
                        .padding(horizontal = 14.dp),
                ) {
                    Icon(
                        if (tab.private) {
                            Icons.Outlined.VisibilityOff
                        } else if (tab.url.startsWith("https://")) {
                            Icons.Outlined.Lock
                        } else {
                            Icons.Outlined.Search
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = fgDim,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if ((addr.field.text.isEmpty() && addr.focused) || (tab.url.isEmpty() && !addr.focused)) {
                            Text(stringResource(KSR.strings.browser_search_or_type_web_address), style = MaterialTheme.typography.bodyMedium, color = fgDim)
                        }
                        inner()
                    }
                    if (addr.focused && addr.field.text.isNotEmpty()) {
                        Icon(
                            Icons.Outlined.Close,
                            stringResource(KSR.strings.browser_clear),
                            Modifier.size(18.dp).clickable { addr.field = androidx.compose.ui.text.input.TextFieldValue("") },
                            tint = fgDim,
                        )
                    }
                }
            },
        )
        IconButton(onClick = onTabs) {
            Box(
                contentAlignment = androidx.compose.ui.Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .border(2.dp, fgDim, androidx.compose.foundation.shape.RoundedCornerShape(7.dp)),
            ) {
                Text(tabCount.toString(), style = MaterialTheme.typography.labelSmall, color = fg)
            }
        }
        IconButton(onClick = onMenu) { Icon(Icons.Outlined.MoreVert, stringResource(KSR.strings.browser_menu), tint = fg) }
    }
}

private data class Suggestion(val label: String, val sub: String?, val target: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

/** Address-bar dropdown: bookmarks and history first, then DuckDuckGo suggestions, plus "Go to" for site-like text. */
@Composable
private fun Suggestions(query: String, onPick: (String) -> Unit, onFill: (String) -> Unit) {
    val q = query.trim()
    val local = remember(q) {
        val store = KanshoBrowser.store
        val marks = store.bookmarks.filter { it.url.contains(q, true) || it.title.contains(q, true) }
            .map { Suggestion(it.title, it.url, it.url, Icons.Outlined.Bookmark) }
        val hist = store.history.filter { it.url.contains(q, true) || it.title.contains(q, true) }
            .map { Suggestion(it.title.ifBlank { it.url }, it.url, it.url, Icons.Outlined.History) }
        (marks + hist).distinctBy { it.target }.take(5)
    }
    val remote by androidx.compose.runtime.produceState(emptyList<String>(), q) {
        value = emptyList()
        kotlinx.coroutines.delay(200)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val conn = java.net.URL("https://duckduckgo.com/ac/?q=" + Uri.encode(q)).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 3000
                conn.readTimeout = 3000
                val arr = org.json.JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                (0 until minOf(arr.length(), 6)).map { arr.getJSONObject(it).getString("phrase") }
            }.getOrDefault(emptyList())
        }
    }
    val looksLikeSite = "." in q && " " !in q
    val items = buildList {
        if (looksLikeSite) add(Suggestion("Go to $q", null, q, Icons.Outlined.Language))
        addAll(local)
        remote.filter { r -> none { it.target == r } }.forEach { add(Suggestion(it, null, it, Icons.Outlined.Search)) }
    }
    androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        LazyColumn {
            items(items) { sg ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(sg.target) }.padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Icon(sg.icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(sg.label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        sg.sub?.let { Text(it, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    IconButton(onClick = { onFill(sg.target) }) { Icon(Icons.AutoMirrored.Outlined.CallMade, stringResource(KSR.strings.browser_fill_in), Modifier.size(18.dp).rotate(-90f)) }
                }
            }
        }
    }
}

/** On a library show's page: "Ep 5 of 12 watched · Continue Ep 6". Continue plays when the next episode's video is known, else opens its page. */
@Composable
private fun ProgressCard(tab: BrowserTab, modifier: Modifier) {
    val info by androidx.compose.runtime.produceState<EpisodeProgress?>(null, tab.url, tab.loading) {
        value = if (tab.loading || tab.url.isEmpty()) null else runCatching { KanshoBrowser.host?.episodeProgress(tab.url) }.getOrNull()
    }
    val p = info ?: return
    val playScope = androidx.compose.runtime.rememberCoroutineScope()
    val media by KanshoBrowser.media.collectAsState()
    androidx.compose.material3.Surface(
        modifier = modifier.padding(12.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 4.dp,
    ) {
        Row(Modifier.padding(start = 16.dp, end = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(p.text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f, fill = false))
            if (p.continueLabel != null && p.nextUrl != null) {
                TextButton(onClick = {
                    val known = MediaStreams.distinct(media.filter { it.page == p.nextUrl })
                    if (known.isEmpty()) {
                        tab.load(p.nextUrl)
                    } else {
                        KanshoBrowser.pauseMedia()
                        playScope.launch { KanshoBrowser.host?.playMedia(PlayRequest(known, emptyList(), tab.title, p.nextUrl, private = tab.private)) }
                    }
                }) { Text(p.continueLabel) }
            }
        }
    }
}

/** Long-press menu for links and images. */
@Composable
private fun ContextMenuDialog(
    el: org.mozilla.geckoview.GeckoSession.ContentDelegate.ContextElement,
    tab: BrowserTab,
    onNewTab: (String) -> Unit,
    onBackgroundTab: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val link = el.linkUri
    val image = if (el.type == org.mozilla.geckoview.GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE) el.srcUri else null

    @Composable
    fun row(label: String, action: () -> Unit) {
        Text(
            label,
            Modifier.fillMaxWidth().clickable {
                action()
                onDismiss()
            }.padding(vertical = 12.dp),
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(KSR.strings.browser_cancel)) } },
        title = { Text((link ?: image).orEmpty(), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall) },
        text = {
            Column {
                if (link != null) {
                    row(stringResource(KSR.strings.browser_open_in_new_tab)) { onNewTab(link) }
                    row(stringResource(KSR.strings.browser_open_in_background_tab)) { onBackgroundTab(link) }
                    row(stringResource(KSR.strings.browser_copy_link)) { copyText(context, link) }
                    row(stringResource(KSR.strings.browser_share_link)) { shareText(context, link) }
                    row(stringResource(KSR.strings.browser_download_link)) { tab.download(link) }
                }
                if (image != null) {
                    row(stringResource(KSR.strings.browser_open_image_in_new_tab)) { onNewTab(image) }
                    row(stringResource(KSR.strings.browser_save_image)) { tab.download(image) }
                    row(stringResource(KSR.strings.browser_copy_image_link)) { copyText(context, image) }
                }
            }
        },
    )
}

/** Find in page bar, shown at the bottom. */
@Composable
private fun FindBar(tab: BrowserTab, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    val noMatches = stringResource(KSR.strings.browser_no_matches)
    fun find(back: Boolean) {
        if (text.isEmpty()) {
            tab.session.finder.clear()
            result = ""
            return
        }
        tab.session.finder.find(text, if (back) org.mozilla.geckoview.GeckoSession.FINDER_FIND_BACKWARDS else 0).accept({ r ->
            result = if (r == null || r.total == 0) noMatches else "${r.current}/${r.total}"
        }, { })
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.material3.TextField(
            value = text,
            onValueChange = {
                text = it
                find(false)
            },
            singleLine = true,
            placeholder = { Text(stringResource(KSR.strings.browser_find_in_page)) },
            modifier = Modifier.weight(1f),
        )
        Text(result, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 6.dp))
        IconButton(onClick = { find(true) }) { Icon(Icons.Outlined.KeyboardArrowUp, stringResource(KSR.strings.browser_previous)) }
        IconButton(onClick = { find(false) }) { Icon(Icons.Outlined.KeyboardArrowDown, stringResource(KSR.strings.browser_next)) }
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(KSR.strings.browser_close)) }
    }
}

/** Browser settings, saved as soon as they change. */
@Composable
private fun BrowserSettingsDialog(
    onDismiss: () -> Unit,
    onSiteSettings: () -> Unit,
    onDownloads: () -> Unit,
    onExternal: () -> Unit,
    onUblock: () -> Unit,
) {
    val store = KanshoBrowser.store
    var engine by remember { mutableStateOf(store.searchEngine) }
    var desktop by remember { mutableStateOf(store.desktopDefault) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(KSR.strings.browser_done)) } },
        title = { Text(stringResource(KSR.strings.browser_browser_settings)) },
        text = {
            Column {
                Text(stringResource(KSR.strings.browser_search_engine), style = MaterialTheme.typography.labelLarge)
                SEARCH_ENGINES.forEach { (id, v) ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            engine = id
                            store.setSearchEngine(id)
                        },
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = engine == id, onClick = {
                            engine = id
                            store.setSearchEngine(id)
                        })
                        Text(v.first)
                    }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(KSR.strings.browser_desktop_site_by_default), Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = desktop, onCheckedChange = {
                        desktop = it
                        store.setDesktopDefault(it)
                    })
                }
                var lockPrivate by remember { mutableStateOf(store.lockPrivateTabs) }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(KSR.strings.browser_lock_private_tabs_separately_ask_for_fin), Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = lockPrivate, onCheckedChange = {
                        lockPrivate = it
                        store.setLockPrivateTabs(it)
                    })
                }
                // KANSHO -->
                var learn by remember { mutableStateOf(store.learnWhileBrowsing) }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(KSR.strings.browser_learn_sites), Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = learn, onCheckedChange = {
                        learn = it
                        store.setLearnWhileBrowsing(it)
                    })
                }
                // <-- KANSHO
                var closePrivate by remember { mutableStateOf(store.closePrivateInBackground) }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(KSR.strings.browser_close_private_tabs_when_the_app_goes_to), Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = closePrivate, onCheckedChange = {
                        closePrivate = it
                        store.setClosePrivateInBackground(it)
                    })
                }
                Text(stringResource(KSR.strings.browser_pop_up_and_desktop_choices_per_site_are), style = MaterialTheme.typography.bodySmall)
                // KANSHO -->
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(stringResource(KSR.strings.browser_tools), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = onSiteSettings) { Text(stringResource(KSR.strings.browser_this_site_s_settings)) }
                TextButton(onClick = onUblock) { Text(stringResource(KSR.strings.browser_ublock_origin_dashboard)) }
                TextButton(onClick = onDownloads) { Text(stringResource(KSR.strings.browser_downloads)) }
                TextButton(onClick = onExternal) { Text(stringResource(KSR.strings.browser_open_in_external_browser)) }
                // <-- KANSHO
            }
        },
    )
}

/** Grid of open pages with close buttons and a New tab action. */
@Composable
private fun TabSwitcher(
    tabs: List<BrowserTab>,
    current: BrowserTab?,
    onSelect: (BrowserTab) -> Unit,
    onClose: (BrowserTab) -> Unit,
    onNew: () -> Unit,
    onNewPrivate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(cs.surface)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(stringResource(KSR.strings.browser_tabs_count, tabs.size), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onNewPrivate) {
                Icon(Icons.Outlined.VisibilityOff, null)
                Text(stringResource(KSR.strings.browser_private))
            }
            TextButton(onClick = onNew) {
                Icon(Icons.Outlined.Add, null)
                Text(stringResource(KSR.strings.browser_new_tab))
            }
            TextButton(onClick = onDismiss) { Text(stringResource(KSR.strings.browser_done)) }
        }
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            gridItems(tabs, key = { it.id }) { t ->
                androidx.compose.material3.Surface(
                    onClick = { onSelect(t) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    color = if (t.private) {
                        androidx.compose.ui.graphics.Color(0xFF2B2B33)
                    } else if (t === current) {
                        cs.secondaryContainer
                    } else {
                        cs.surfaceContainerHigh
                    },
                ) {
                    Column(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 14.dp, end = 4.dp).height(96.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(
                                (if (t.private) "\uD83D\uDD76 " else "") + t.title.ifBlank { t.host.ifBlank { if (t.private) stringResource(KSR.strings.browser_private_tab) else stringResource(KSR.strings.browser_new_tab) } },
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onClose(t) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.Close, stringResource(KSR.strings.browser_close_tab), Modifier.size(18.dp))
                            }
                        }
                        Text(
                            t.host.removePrefix("www.").ifBlank { t.url },
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
// <-- KANSHO

@Composable
private fun Banners(
    tab: BrowserTab,
    popup: Pair<BrowserTab, String>?,
    cloudflareUrl: String?,
    onDismissPopup: () -> Unit,
    onAllowOnce: (Pair<BrowserTab, String>) -> Unit,
    onAllowAlways: (Pair<BrowserTab, String>) -> Unit,
    onDismissCloudflare: () -> Unit,
) {
    if (popup != null) {
        Card(Modifier.fillMaxWidth().padding(8.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text(stringResource(KSR.strings.browser_popup_blocked, popup.first.host))
                Row {
                    TextButton(onClick = { onAllowOnce(popup) }) { Text(stringResource(KSR.strings.browser_allow_once)) }
                    TextButton(onClick = { onAllowAlways(popup) }) { Text(stringResource(KSR.strings.browser_always_for_this_site)) }
                    TextButton(onClick = onDismissPopup) { Text(stringResource(KSR.strings.browser_dismiss)) }
                }
            }
        }
    }
    if (cloudflareUrl != null) {
        Card(Modifier.fillMaxWidth().padding(8.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text(stringResource(KSR.strings.browser_this_site_is_showing_a_cloudflare_check))
                TextButton(onClick = onDismissCloudflare) { Text(stringResource(KSR.strings.browser_dismiss)) }
            }
        }
    }
}

@Composable
private fun ListPanel(
    title: String,
    entries: List<Pair<String, String>>,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
    onClear: (() -> Unit)? = null,
) {
    Card(Modifier.fillMaxSize()) {
        Column {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Row {
                    if (onClear != null) TextButton(onClick = onClear) { Text(stringResource(KSR.strings.browser_clear)) }
                    TextButton(onClick = onClose) { Text(stringResource(KSR.strings.browser_close)) }
                }
            }
            LazyColumn {
                items(entries) { (name, url) ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(url) }.padding(12.dp)) {
                        Text(name, maxLines = 1)
                        Text(url, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun SiteSettingsDialog(tab: BrowserTab, onDismiss: () -> Unit) {
    val host = tab.host
    var popups by remember { mutableStateOf(host in KanshoBrowser.popupPolicy.alwaysAllowedHosts()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(KSR.strings.browser_done)) } },
        title = { Text(host.ifBlank { stringResource(KSR.strings.browser_site_settings) }) },
        text = {
            Column {
                Row(Modifier.clickable { tab.toggleDesktop() }.padding(vertical = 8.dp)) {
                    Text(if (tab.desktop) "Desktop site: on (tap to switch off)" else "Desktop site: off (tap to switch on)")
                }
                Row(
                    Modifier.clickable {
                        if (popups) KanshoBrowser.popupPolicy.revoke(host) else KanshoBrowser.popupPolicy.allowAlways(host)
                        popups = !popups
                    }.padding(vertical = 8.dp),
                ) {
                    Text(if (popups) "Pop-ups: allowed (tap to block)" else "Pop-ups: blocked (tap to allow)")
                }
                Text(stringResource(KSR.strings.browser_ad_blocking_for_this_site_use_the_ublock), style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}

// KANSHO -->
/** "Kanshō learned <site>. Find it in Browse." with an Undo, shown when learning while browsing saved a new site. */
@Composable
private fun LearnedSnackbar(modifier: Modifier = Modifier) {
    val host = remember { androidx.compose.material3.SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        KanshoBrowser.learned.collect { event ->
            val result = host.showSnackbar(
                message = context.getString(KSR.strings.learned_site.resourceId, event.name),
                actionLabel = context.getString(KSR.strings.learned_undo.resourceId),
                duration = androidx.compose.material3.SnackbarDuration.Long,
            )
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) KanshoBrowser.undoLearned(event)
        }
    }
    androidx.compose.material3.SnackbarHost(host, modifier)
}
// <-- KANSHO
