package eu.kanade.tachiyomi.ui.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.net.toUri
import dev.lilrajoo.kansho.browser.CapturedMedia
import dev.lilrajoo.kansho.browser.KanshoBrowser
import dev.lilrajoo.kansho.browser.KanshoBrowserHost
import dev.lilrajoo.kansho.browser.PageSubtitles
import dev.lilrajoo.kansho.browser.PlayRequest
import dev.lilrajoo.kansho.browser.StreamFacts
import dev.lilrajoo.kansho.browser.Teach
import dev.lilrajoo.kansho.browser.TeachPicks
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.player.StandalonePlay
import dev.lilrajoo.kansho.player.StandaloneStream
import dev.lilrajoo.kansho.web.WebViewRenderer
import dev.lilrajoo.kansho.websource.DetectionOutcome
import dev.lilrajoo.kansho.websource.DetectionReport
import dev.lilrajoo.kansho.websource.ListingSelectors
import dev.lilrajoo.kansho.websource.ReportStep
import dev.lilrajoo.kansho.websource.SiteConfig
import dev.lilrajoo.kansho.websource.SiteDetector
import dev.lilrajoo.kansho.websource.TeachSelectors
import dev.lilrajoo.kansho.websource.TitleCleaner
import dev.lilrajoo.kansho.websource.WebsiteStore
import dev.lilrajoo.kansho.websource.detectWebsite
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
/** A "Save to library" tap on a page whose site isn't a website source yet; waits for the user's yes. */
private data class PendingSave(val url: String, val title: String)

private val pendingSave = MutableStateFlow<PendingSave?>(null)
private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

/** Wires the browser to the app: playing streams, saving to the library, and finishing teach mode. */
fun installKanshoBrowserHost(context: Context) {
    val app = context.applicationContext
    KanshoBrowser.host = object : KanshoBrowserHost {
        private val prober by lazy { StreamProber(Injekt.get<NetworkHelper>().nonCloudflareClient) }

        // Plays in Kanshō's own mpv player with the page's Referer, User-Agent and cookies.
        override suspend fun playMedia(request: PlayRequest) {
            val ranked = rank(request)
            if (ranked.isEmpty()) return
            val site = request.pageUrl.toUri().host.orEmpty().removePrefix("www.")
            // The page's own subtitle files, then the ones listed inside the video.
            val (main, mainFacts) = ranked.first()
            val subtitles = (
                request.subtitles.map { it to it.label.ifBlank { PageSubtitles.language(it.url) } } +
                    mainFacts.subtitles.map { CapturedMedia(it.url, request.pageUrl, main.headers) to it.name }
                ).distinctBy { (s, _) -> s.url }
                .mapIndexed { i, (s, name) -> s to name.ifBlank { app.stringResource(KSR.strings.player_page_subtitle, i + 1) } }
            val play = StandalonePlay(
                title = TitleCleaner.clean(request.pageTitle, site.substringBeforeLast('.')).ifBlank { site },
                site = site,
                streams = ranked.flatMapIndexed { i, (m, facts) -> choices(m, facts, withQualities = i < 4) },
                subtitles = subtitles.map { (s, name) -> Track(s.url, name) },
                subtitleHeaders = subtitles.associate { (s, _) -> s.url to s.headers },
                pageTitle = request.pageTitle,
                pageUrl = request.pageUrl,
                resumeKey = request.pageUrl.takeUnless { request.private || it.isBlank() },
            )
            app.startActivity(PlayerActivity.newStandaloneIntent(app, play).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        private suspend fun rank(request: PlayRequest) =
            prober.rank(request.streams, keepOrder = request.chosen)

        /** The stream at its best, then each quality in it on its own. */
        private fun choices(m: CapturedMedia, f: StreamFacts, withQualities: Boolean): List<StandaloneStream> {
            val hls = StreamProber.kindOf(m) == "hls"
            val qualities = if (withQualities) f.qualities else emptyList()
            if (qualities.isEmpty()) return listOf(StandaloneStream(m.url, m.headers, label(m, f), hls))
            val host = m.url.toUri().host.orEmpty()
            val best = StandaloneStream(m.url, m.headers, app.stringResource(KSR.strings.player_quality_best) + " · " + label(m, f), hls)
            return listOf(best) + qualities.map { q ->
                val name = q.height?.let { "${it}p" } ?: "${q.bandwidth / 1000} kbps"
                StandaloneStream(q.url ?: m.url, m.headers, "$name · $host", hls, q.bandwidth.takeIf { q.url == null })
            }
        }

        /** "1080p · 24:10 · host" for the player's quality list. A file's length is a guess, so it isn't shown. */
        private fun label(m: CapturedMedia, f: StreamFacts): String = listOfNotNull(
            f.height?.let { "${it}p" },
            f.seconds?.takeIf { it >= 1 && StreamProber.kindOf(m) != "file" }?.let { DateUtils.formatElapsedTime(it.toLong()) },
            m.url.toUri().host,
        ).joinToString(" · ")

        // Secondary choice: whichever installed video player (mpv, VLC...) accepts it, with its headers.
        override suspend fun playMediaExternal(request: PlayRequest) {
            val media = (if (request.chosen || request.streams.size == 1) request.streams.map { it to StreamFacts(true) } else rank(request)).firstOrNull()?.first ?: return
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse(media.url), "video/*")
                .putExtra("headers", media.headers.flatMap { listOf(it.key, it.value) }.toTypedArray())
                .putExtra("http-header-fields", media.headers.entries.joinToString(",") { "${it.key}: ${it.value}" })
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(Intent.createChooser(intent, "Play").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        override fun saveToLibrary(url: String, title: String) {
            val host = url.toUri().host
            if (host.isNullOrBlank() || !url.startsWith("http")) {
                toast(app, app.stringResource(KSR.strings.library_save_no_page))
                return
            }
            val site = Injekt.get<WebsiteStore>().sites.value.firstOrNull { it.id == SiteDetector.idFor(host) }
            if (site != null) {
                scope.launch { saveEntry(app, site, url, title) }
            } else {
                pendingSave.value = PendingSave(url, title)
            }
        }

        override fun addSiteFromPage(url: String) {
            val host = url.toUri().host
            if (host.isNullOrBlank() || !url.startsWith("http")) {
                toast(app, app.stringResource(KSR.strings.library_save_no_page))
                return
            }
            toast(app, app.stringResource(KSR.strings.website_detecting))
            scope.launch {
                val out = withContext(Dispatchers.IO) { runCatching { detectWebsite(Injekt.get<NetworkHelper>(), url, WebViewRenderer) }.getOrNull() }
                if (out is DetectionOutcome.Success) {
                    Injekt.get<WebsiteStore>().save(out.config)
                    toast(app, app.stringResource(KSR.strings.website_saved, out.config.name))
                } else {
                    // Couldn't read it automatically (or a bot check): teach Kanshō on this very page, in place.
                    Teach.begin(url)
                    toast(app, app.stringResource(KSR.strings.teach_started))
                }
            }
        }

        override suspend fun authenticate(activity: android.app.Activity, title: String): Boolean {
            val fa = activity as? androidx.fragment.app.FragmentActivity ?: return true
            return with(eu.kanade.tachiyomi.util.system.AuthenticatorUtil) { fa.authenticate(title, null) }
        }

        override suspend fun episodeProgress(url: String): dev.lilrajoo.kansho.browser.EpisodeProgress? = withContext(Dispatchers.IO) {
            val host = url.toUri().host ?: return@withContext null
            val site = Injekt.get<WebsiteStore>().sites.value.firstOrNull { it.id == SiteDetector.idFor(host) } ?: return@withContext null
            val clean = url.substringBefore('#')
            val getManga = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>()
            val manga = (getManga.await(clean, site.id) ?: getManga.await(clean.removeSuffix("/"), site.id))
                ?.takeIf { it.favorite } ?: return@withContext null
            val episodes = Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>().await(manga.id)
                .sortedBy { it.chapterNumber }
            if (episodes.isEmpty()) return@withContext null
            fun num(d: Double) = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()
            val watched = episodes.count { it.read }
            val next = episodes.firstOrNull { !it.read }
            val last = episodes.lastOrNull { it.read }
            val text = when {
                watched == 0 -> app.stringResource(KSR.strings.episode_progress_none, episodes.size.toString())
                next == null -> app.stringResource(KSR.strings.episode_all_watched, episodes.size.toString())
                else -> app.stringResource(KSR.strings.episode_progress, num(last?.chapterNumber ?: watched.toDouble()), episodes.size.toString())
            }
            val nextUrl = next?.let { runCatching { java.net.URI(site.listingUrl).resolve(it.url).toString() }.getOrNull() }
            dev.lilrajoo.kansho.browser.EpisodeProgress(
                text,
                next?.let { app.stringResource(KSR.strings.episode_continue, num(if (it.chapterNumber >= 0) it.chapterNumber else (watched + 1).toDouble())) },
                nextUrl,
            )
        }

        override fun siteLearned(host: String, picks: dev.lilrajoo.kansho.browser.LearnedPicks): dev.lilrajoo.kansho.browser.LearnEvent? {
            val store = Injekt.get<WebsiteStore>()
            val id = SiteDetector.idFor(host)
            val existing = store.sites.value.firstOrNull { it.id == id }
            val step = ReportStep("Learned while you browsed", true, listOfNotNull("show list", picks.episode?.let { "episode list" }, picks.video?.let { "video" }).joinToString(", "))
            if (existing == null) {
                val config = SiteConfig(
                    id = id,
                    name = host.removePrefix("www."),
                    baseUrl = SiteDetector.originOf(picks.listUrl),
                    listingUrl = picks.listUrl,
                    listing = ListingSelectors(picks.show),
                    report = DetectionReport(listOf(step)),
                    taught = TeachSelectors(picks.show, picks.episode, picks.video),
                )
                store.save(config)
                return dev.lilrajoo.kansho.browser.LearnEvent(host, config.name, true, null)
            }
            // A saved site keeps what it has: only the selectors it is missing are filled in.
            val taught = existing.taught
            val show = taught?.show ?: if (existing.listing == null) picks.show else null
            val episode = taught?.episode ?: picks.episode
            val video = taught?.video ?: picks.video
            if (show == taught?.show && episode == taught?.episode && video == taught?.video) return null
            store.save(
                existing.copy(
                    listing = existing.listing ?: show?.let { ListingSelectors(it) },
                    taught = TeachSelectors(show ?: taught?.show, episode, video),
                    report = DetectionReport(existing.report.steps + step),
                ),
            )
            return dev.lilrajoo.kansho.browser.LearnEvent(host, existing.name, false, existing)
        }

        override fun undoLearned(event: dev.lilrajoo.kansho.browser.LearnEvent) {
            val store = Injekt.get<WebsiteStore>()
            (event.previous as? SiteConfig)?.let { store.save(it) } ?: store.remove(SiteDetector.idFor(event.host))
        }

        override fun teachDone(startUrl: String, picks: TeachPicks) {
            val store = Injekt.get<WebsiteStore>()
            val host = startUrl.toUri().host.orEmpty()
            val existing = store.sites.value.firstOrNull { it.id == SiteDetector.idFor(host) }
            val taught = TeachSelectors(picks.show, picks.episode, picks.video)
            val step = ReportStep("Taught by you", true, listOfNotNull(picks.show?.let { "show list" }, picks.episode?.let { "episode list" }, picks.video?.let { "video" }).joinToString(", "))
            val config = existing?.copy(
                listing = picks.show?.let { ListingSelectors(it) } ?: existing.listing,
                taught = TeachSelectors(
                    picks.show ?: existing.taught?.show,
                    picks.episode ?: existing.taught?.episode,
                    picks.video ?: existing.taught?.video,
                ),
                report = DetectionReport(existing.report.steps + step),
            ) ?: SiteConfig(
                id = SiteDetector.idFor(host),
                name = host.removePrefix("www."),
                baseUrl = SiteDetector.originOf(startUrl),
                listingUrl = startUrl,
                listing = picks.show?.let { ListingSelectors(it) },
                report = DetectionReport(listOf(step)),
                taught = taught,
            )
            store.save(config)
            toast(app, app.stringResource(KSR.strings.teach_saved, config.name))
        }
    }
}

/** For a library entry from a website source whose site is in Live mode: the real page to open, else null. */
suspend fun liveUrlForEntry(mangaId: Long): String? {
    val manga = withContext(Dispatchers.IO) { Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId) } ?: return null
    val site = Injekt.get<WebsiteStore>().sites.value.firstOrNull { it.id == manga.source } ?: return null
    if (!site.useLive()) return null
    return runCatching { java.net.URI(site.listingUrl).resolve(manga.url).toString() }.getOrNull()
}

/** Adds [url] to the library under [site]. Waits for the source to be registered first. */
private suspend fun saveEntry(context: Context, site: SiteConfig, url: String, title: String) {
    val sources = Injekt.get<SourceManager>()
    var tries = 0
    while (sources.get(site.id) == null && tries++ < 20) delay(150)
    val clean = title.substringBefore(" | ").substringBefore(" - ").trim().ifBlank { site.name }
    val added = withContext(Dispatchers.IO) {
        val local = Injekt.get<NetworkToLocalManga>().invoke(
            Manga.create().copy(url = url, ogTitle = clean, source = site.id),
        )
        if (local.favorite) {
            false
        } else {
            Injekt.get<UpdateManga>().awaitUpdateFavorite(local.id, true)
            true
        }
    }
    toast(context, context.stringResource(if (added) KSR.strings.library_saved else KSR.strings.library_already, clean))
}

/** Shows the "add this site first?" question raised by Save to library. Include once per browser screen. */
@Composable
fun SaveToLibraryDialog() {
    val pending by pendingSave.collectAsState()
    val p = pending ?: return
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val host = p.url.toUri().host.orEmpty()
    AlertDialog(
        onDismissRequest = { pendingSave.value = null },
        title = { Text(stringResource(KSR.strings.library_add_site_title)) },
        text = { Text(stringResource(KSR.strings.library_add_site_body, host)) },
        confirmButton = {
            TextButton(onClick = {
                pendingSave.value = null
                scope.launch {
                    val origin = SiteDetector.originOf(p.url)
                    val site = when (val out = withContext(Dispatchers.IO) { runCatching { detectWebsite(Injekt.get<NetworkHelper>(), origin, WebViewRenderer) }.getOrNull() }) {
                        is DetectionOutcome.Success -> out.config
                        else -> SiteConfig(
                            id = SiteDetector.idFor(host),
                            name = host.removePrefix("www."),
                            baseUrl = origin,
                            listingUrl = origin,
                            report = DetectionReport(listOf(ReportStep("Detection", false, "Layout not detected; added from the page you saved"))),
                        )
                    }
                    Injekt.get<WebsiteStore>().save(site)
                    saveEntry(context, site, p.url, p.title)
                }
            }) { Text(stringResource(KSR.strings.library_add_site_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = { pendingSave.value = null }) { Text(stringResource(tachiyomi.i18n.MR.strings.action_cancel)) }
        },
    )
}
// <-- KANSHO
