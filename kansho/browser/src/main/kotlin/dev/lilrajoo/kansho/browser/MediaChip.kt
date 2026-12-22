package dev.lilrajoo.kansho.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.i18n.stringResource

// KANSHO -->
/** Which of the streams a page requested are worth offering: each once, masters before variants. */
object MediaStreams {
    /** The address without query string and fragment, which is what identifies a stream. */
    fun key(url: String): String = url.substringBefore('#').substringBefore('?')

    private val VARIANT = Regex("""(?i)(chunk|variant|segment|media[_-]?\d|[_/-]\d{3,4}p?\.m3u8|/\d{3,4}p?/|_\d+\.m3u8)""")

    internal fun hostOf(url: String): String? = runCatching { java.net.URI(url).host }.getOrNull()

    private fun isPlaylist(m: CapturedMedia) = m.kind == "hls" || m.kind == "dash" || key(m.url).let { it.endsWith(".m3u8", true) || it.endsWith(".mpd", true) }

    /** A stream may be requested just before the address changes. */
    private const val EARLY_MS = 1_000L

    /** What the page [url] loaded, preferring what came after it opened at [since]: older ones are from the episode before. */
    fun ofPage(all: List<CapturedMedia>, url: String, host: String, since: Long): List<CapturedMedia> {
        val here = all.filter { it.page == url || (host.isNotEmpty() && hostOf(it.page) == host) }
        return here.filter { it.capturedAt >= since - EARLY_MS }.ifEmpty { here }
    }

    fun forPage(all: List<CapturedMedia>, url: String, host: String, since: Long): List<CapturedMedia> = distinct(ofPage(all, url, host, since))

    private fun directory(key: String) = key.substringBeforeLast('/', "")

    fun distinct(all: List<CapturedMedia>): List<CapturedMedia> {
        // Same stream through several requests: keep the newest (its token is the freshest), in first-seen order.
        val byKey = LinkedHashMap<String, CapturedMedia>()
        all.forEach { m ->
            val k = key(m.url)
            byKey.remove(k)?.let { byKey[k] = m } ?: run { byKey[k] = m }
        }
        val keys = byKey.keys.toList()
        val keep = keys.filter { k ->
            val host = hostOf(k)
            val sameHost = keys.filter { it != k && hostOf(it) == host }
            val variantLike = VARIANT.containsMatchIn(k)
            // A variant playlist hides behind a master from the same host that doesn't look like a variant,
            // or one that sits in a shallower folder of the same path.
            // Only a playlist can be the master: an ad file on the same host must not hide the video.
            val playlists = sameHost.filter { isPlaylist(byKey.getValue(it)) }
            val hasMaster = playlists.any { !VARIANT.containsMatchIn(it) }
            val inside = playlists.any { other ->
                val folder = directory(other)
                folder.count { it == '/' } > 2 && directory(k).startsWith("$folder/")
            }
            !((variantLike && hasMaster) || inside)
        }
        return keep.ifEmpty { keys.take(1) }.mapNotNull { byKey[it] }
    }
}

/**
 * A small pill at the bottom of the page when the page played a stream: "Play in Kanshō", ⋮ for the other player and
 * for choosing between several streams, × or a swipe to dismiss. Floats over the page, so it never moves content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MediaChip(tab: BrowserTab, modifier: Modifier = Modifier) {
    val media by KanshoBrowser.media.collectAsState()
    val streams = remember(media, tab.url, tab.navigatedAt) { MediaStreams.forPage(media, tab.url, tab.host, tab.navigatedAt) }
    val scope = rememberCoroutineScope()
    var finding by remember(tab.id) { mutableStateOf(false) }
    var dismissed by remember(tab.id) { mutableStateOf(emptySet<String>()) }
    var menu by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }

    val shown = streams.filter { MediaStreams.key(it.url) !in dismissed }
    if (shown.isEmpty()) return
    val request = {
        val subs = KanshoBrowser.subtitles.value.filter { it.capturedAt >= tab.navigatedAt - 1_000 && MediaStreams.hostOf(it.page) == tab.host }
        PlayRequest(shown, PageSubtitles.usable(subs), tab.title, tab.url, private = tab.private)
    }
    val find: (suspend () -> Unit) -> Unit = { action ->
        if (!finding) {
            finding = true
            KanshoBrowser.pauseMedia()
            scope.launch {
                try {
                    action()
                } finally {
                    finding = false
                }
            }
        }
    }
    val dismissCurrent = { dismissed = dismissed + shown.map { MediaStreams.key(it.url) } }

    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it != SwipeToDismissBoxValue.Settled) dismissCurrent()
        true
    })
    SwipeToDismissBox(state = swipe, backgroundContent = {}, modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp, shadowElevation = 4.dp, color = MaterialTheme.colorScheme.secondaryContainer) {
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clickable(enabled = !finding) { find { KanshoBrowser.host?.playMedia(request()) } }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (finding) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp))
                    }
                    Text(stringResource(if (finding) KSR.strings.browser_finding_video else KSR.strings.browser_play_in_kansho), style = MaterialTheme.typography.labelLarge)
                }
                Box {
                    IconButton(onClick = { menu = true }, Modifier.size(40.dp)) { Icon(Icons.Outlined.MoreVert, stringResource(KSR.strings.browser_more_options)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_other_player)) }, onClick = {
                            menu = false
                            find { KanshoBrowser.host?.playMediaExternal(request()) }
                        })
                        if (shown.size > 1) {
                            DropdownMenuItem(text = { Text(stringResource(KSR.strings.browser_choose_stream)) }, onClick = {
                                menu = false
                                sheet = true
                            })
                        }
                    }
                }
                IconButton(onClick = dismissCurrent, Modifier.size(40.dp)) { Icon(Icons.Outlined.Close, stringResource(KSR.strings.browser_dismiss)) }
            }
        }
    }
    if (sheet) {
        ModalBottomSheet(onDismissRequest = { sheet = false }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text(stringResource(KSR.strings.browser_choose_stream), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                shown.forEach { m ->
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            sheet = false
                            find { KanshoBrowser.host?.playMedia(request().copy(streams = listOf(m) + (shown - m), chosen = true)) }
                        }.padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(MediaStreams.key(m.url).substringAfterLast('/').ifBlank { m.url }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(MediaStreams.hostOf(m.url).orEmpty(), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
        }
    }
}
// <-- KANSHO
