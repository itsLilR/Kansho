package dev.lilrajoo.kansho.browser

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.lilrajoo.kansho.adblock.AdblockManager
import org.mozilla.geckoview.GeckoView

// KANSHO -->
/** Browser pages that outlive the screen showing them. */
object BrowserHolder {
    val tabs = androidx.compose.runtime.mutableStateListOf<BrowserTab>()
    var current by mutableStateOf<BrowserTab?>(null)
    var blockedPopup by mutableStateOf<Pair<BrowserTab, String>?>(null)
    var fullscreen by mutableStateOf(false)
    var nextId = 1L
    var lastKey = 0L

    /** A page another screen wants shown (e.g. a website source in Live view); the Browser tab opens it. */
    var openRequest by mutableStateOf<Pair<Long, String>?>(null)
    fun open(url: String) {
        openRequest = System.nanoTime() to url
    }
}
// <-- KANSHO

private enum class Panel { None, Bookmarks, History, SiteSettings }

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

    fun newTab(url: String?) {
        val tab = BrowserTab(context, h.nextId++, { t, uri -> h.blockedPopup = t to uri }, { h.fullscreen = it })
        tabs.add(tab)
        current = tab
        tab.load(url ?: "https://duckduckgo.com/")
    }

    LaunchedEffect(tabs.isEmpty()) {
        if (tabs.isEmpty()) {
            if (openKey != 0L) h.lastKey = openKey
            newTab(startUrl)
        }
    }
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
    BackHandler {
        when {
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
            BrowserTopBar(tabs, tab, onSelect = { current = it }, onNew = { newTab(null) }, onClose = { t ->
                t.close()
                tabs.remove(t)
                if (tabs.isEmpty()) {
                    onExit()
                } else if (current == t) {
                    current = tabs.last()
                }
            }, onMenu = { menu = true })
            Box {
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(if (tab.desktop) "Mobile site" else "Desktop site") }, onClick = {
                        menu = false
                        tab.toggleDesktop()
                    })
                    DropdownMenuItem(text = { Text("Bookmarks") }, onClick = {
                        menu = false
                        panel = Panel.Bookmarks
                    })
                    DropdownMenuItem(text = { Text("History") }, onClick = {
                        menu = false
                        panel = Panel.History
                    })
                    DropdownMenuItem(text = { Text("Site settings") }, onClick = {
                        menu = false
                        panel = Panel.SiteSettings
                    })
                    DropdownMenuItem(text = { Text("uBlock Origin dashboard") }, onClick = {
                        menu = false
                        AdblockManager.extension?.metaData?.optionsPageUrl?.let { newTab(it) }
                    })
                    DropdownMenuItem(text = { Text("Downloads") }, onClick = {
                        menu = false
                        context.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                    DropdownMenuItem(text = { Text("Open in external browser") }, onClick = {
                        menu = false
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(tab.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                    // KANSHO -->
                    DropdownMenuItem(text = { Text("Add this site to Kanshō") }, onClick = {
                        menu = false
                        KanshoBrowser.host?.addSiteFromPage(tab.url)
                    })
                    // <-- KANSHO
                    DropdownMenuItem(text = { Text("Save to library") }, onClick = {
                        menu = false
                        KanshoBrowser.host?.saveToLibrary(tab.url, tab.title)
                    })
                }
            }
            // KANSHO -->
            TeachBanner(onDone = { picks ->
                KanshoBrowser.host?.teachDone(Teach.state.value?.startUrl ?: tab.url, picks)
                onExit()
            })
            // <-- KANSHO
            if (tab.loading) LinearProgressIndicator(progress = { tab.progress / 100f }, modifier = Modifier.fillMaxWidth())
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
            when (panel) {
                Panel.Bookmarks -> ListPanel(
                    "Bookmarks",
                    KanshoBrowser.store.bookmarks.map { it.title to it.url },
                    onPick = {
                        tab?.load(it)
                        panel = Panel.None
                    },
                    onClose = { panel = Panel.None },
                )
                Panel.History -> ListPanel(
                    "History",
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
        }

        if (!fullscreen && tab != null) {
            BrowserBottomBar(tab)
        }
    }
}

// KANSHO -->
/** Teach-mode controls: which tap is wanted now, what was captured, and Next / Skip / Cancel. */
@Composable
private fun TeachBanner(onDone: (TeachPicks) -> Unit) {
    val state by Teach.state.collectAsState()
    val s = state ?: return
    val what = when (s.step) {
        TeachStep.SHOW -> "Tap one show in the list of shows"
        TeachStep.EPISODE -> "Open a show, then tap one episode in its episode list"
        TeachStep.VIDEO -> "Open an episode, then tap the video player"
    }
    Card(Modifier.fillMaxWidth().padding(8.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text("Teach Kanshō · step ${s.step.ordinal + 1} of 3", style = MaterialTheme.typography.labelLarge)
            Text(if (s.paused) "Taps are passed to the page. Resume when you're on the right page." else what)
            s.currentPick?.let { Text("Got it: ${it.count} match" + (if (it.count == 1) "" else "es") + (if (it.sample.isNotBlank()) " (\"${it.sample}\")" else ""), style = MaterialTheme.typography.bodySmall) }
            Row {
                TextButton(onClick = { Teach.setPaused(!s.paused) }) { Text(if (s.paused) "Resume picking" else "Browse (pause picking)") }
                TextButton(onClick = { Teach.next()?.let(onDone) }, enabled = s.currentPick != null) {
                    Text(if (s.step == TeachStep.VIDEO) "Finish" else "Next")
                }
            }
            Row {
                if (s.step != TeachStep.SHOW) TextButton(onClick = { Teach.next()?.let(onDone) }) { Text("Skip") }
                if (s.step != TeachStep.VIDEO && s.picks.isNotEmpty()) TextButton(onClick = { Teach.finishNow()?.let(onDone) }) { Text("Finish now") }
                TextButton(onClick = { Teach.cancel() }) { Text("Cancel") }
            }
        }
    }
}
// <-- KANSHO

@Composable
private fun BrowserTopBar(
    tabs: List<BrowserTab>,
    tab: BrowserTab,
    onSelect: (BrowserTab) -> Unit,
    onNew: () -> Unit,
    onClose: (BrowserTab) -> Unit,
    onMenu: () -> Unit,
) {
    var text by remember(tab.id) { mutableStateOf(tab.url) }
    // Follow navigation unless the user is typing
    LaunchedEffect(tab.url) { text = tab.url }
    Column {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
            items(tabs, key = { it.id }) { t ->
                FilterChip(
                    selected = t === tab,
                    onClick = { onSelect(t) },
                    label = { Text(t.title.ifBlank { t.host.ifBlank { "New tab" } }.take(18)) },
                    trailingIcon = {
                        Icon(Icons.Outlined.Close, "Close tab", Modifier.clickable { onClose(t) })
                    },
                )
            }
            item { IconButton(onClick = onNew) { Icon(Icons.Outlined.Add, "New tab") } }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            // KANSHO --> slim Chrome-style address pill
            androidx.compose.foundation.text.BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium.copy(
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(
                    androidx.compose.material3.MaterialTheme.colorScheme.primary,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri),
                keyboardActions = KeyboardActions(onGo = { tab.load(text) }),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    .height(40.dp),
                decorationBox = { inner ->
                    Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest, androidx.compose.foundation.shape.RoundedCornerShape(50))
                            .padding(horizontal = 14.dp),
                    ) {
                        Icon(
                            if (text.startsWith("https://")) Icons.Outlined.Lock else Icons.Outlined.Search,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                            if (text.isEmpty()) {
                                androidx.compose.material3.Text(
                                    "Search or type web address",
                                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    }
                },
            )
            // <-- KANSHO
            IconButton(onClick = onMenu) { Icon(Icons.Outlined.MoreVert, "Menu") }
        }
    }
}

@Composable
private fun BrowserBottomBar(tab: BrowserTab) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        IconButton(onClick = { tab.session.goBack() }, enabled = tab.canGoBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
        }
        IconButton(onClick = { tab.session.goForward() }, enabled = tab.canGoForward) {
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Forward")
        }
        IconButton(onClick = { if (tab.loading) tab.session.stop() else tab.session.reload() }) {
            Icon(if (tab.loading) Icons.Outlined.Close else Icons.Outlined.Refresh, "Refresh")
        }
        var bookmarked by remember(tab.url) { mutableStateOf(KanshoBrowser.store.isBookmarked(tab.url)) }
        IconButton(onClick = {
            KanshoBrowser.store.toggleBookmark(tab.url, tab.title)
            bookmarked = KanshoBrowser.store.isBookmarked(tab.url)
        }) {
            Icon(if (bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, "Bookmark")
        }
    }
}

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
    val media by KanshoBrowser.media.collectAsState()
    val here = media.filter { it.page == tab.url || (tab.host.isNotEmpty() && Uri.parse(it.page).host == tab.host) }

    if (popup != null) {
        Card(Modifier.fillMaxWidth().padding(8.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("Pop-up blocked on ${popup.first.host}")
                Row {
                    TextButton(onClick = { onAllowOnce(popup) }) { Text("Allow once") }
                    TextButton(onClick = { onAllowAlways(popup) }) { Text("Always for this site") }
                    TextButton(onClick = onDismissPopup) { Text("Dismiss") }
                }
            }
        }
    }
    if (cloudflareUrl != null) {
        Card(Modifier.fillMaxWidth().padding(8.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("This site is showing a Cloudflare check. Complete it in the page below; Kanshō will reuse the result.")
                TextButton(onClick = onDismissCloudflare) { Text("Dismiss") }
            }
        }
    }
    if (here.isNotEmpty()) {
        Card(Modifier.fillMaxWidth().padding(8.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("Video found on this page", style = MaterialTheme.typography.labelLarge)
                here.takeLast(3).forEach { m ->
                    AssistChip(
                        onClick = { KanshoBrowser.host?.playMedia(m) },
                        label = { Text("Play in Kanshō: ${m.url.substringAfterLast('/').substringBefore('?').take(28)}") },
                    )
                    // KANSHO -->
                    AssistChip(
                        onClick = { KanshoBrowser.host?.playMediaExternal(m) },
                        label = { Text("Other player") },
                    )
                    // <-- KANSHO
                }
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
                    if (onClear != null) TextButton(onClick = onClear) { Text("Clear") }
                    TextButton(onClick = onClose) { Text("Close") }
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
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        title = { Text(host.ifBlank { "Site settings" }) },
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
                Text("Ad blocking for this site: use the uBlock Origin dashboard.", style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}
