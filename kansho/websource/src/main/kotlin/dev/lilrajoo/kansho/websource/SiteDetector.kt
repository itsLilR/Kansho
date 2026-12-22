package dev.lilrajoo.kansho.websource

import org.jsoup.Jsoup
import java.net.URI
import java.security.MessageDigest

// KANSHO -->
data class FetchResult(val code: Int, val body: String, val finalUrl: String)

/** Fetches one page. Implemented over the app's OkHttp client (which reuses Cloudflare cookies the user earned). */
fun interface PageFetcher {
    suspend fun fetch(url: String): FetchResult
}

/** [runCatching] for suspend calls: still lets cancellation through, so closing the dialog stops the detection. */
internal inline fun <T> suspendCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}

/**
 * Detection pipeline: site identity → search → listing → one sample title page.
 * No per-site code. Never tries to get past a bot check: it reports [DetectionOutcome.Blocked] instead.
 */
class SiteDetector(
    private val fetcher: PageFetcher,
    private val pauseMillis: Long = 2000,
    private val renderer: PageRenderer? = null,
) {

    suspend fun detect(inputUrl: String): DetectionOutcome {
        val steps = mutableListOf<ReportStep>()
        fun report() = DetectionReport(steps.toList())

        val url = normaliseUrl(inputUrl) ?: return DetectionOutcome.Failed("That doesn't look like a web address.", report())
        val home = suspendCatching { fetcher.fetch(url) }.getOrElse {
            steps += ReportStep("Load page", false, it.message ?: it.javaClass.simpleName)
            return DetectionOutcome.Failed("Couldn't load the page.", report())
        }
        if (PageAnalyzer.isBrowserOnly(home.body)) {
            val site = home.finalUrl.substringAfter("://").substringBefore('/')
            return DetectionOutcome.Failed(SiteProblems.browserOnly(site), report())
        }
        if (PageAnalyzer.looksBlocked(home.code, home.body)) {
            steps += ReportStep("Load page", false, "Bot check or access wall (HTTP ${home.code})")
            return DetectionOutcome.Blocked(report())
        }
        if (home.code !in 200..299) {
            steps += ReportStep("Load page", false, "HTTP ${home.code}")
            return DetectionOutcome.Failed("The site answered with HTTP ${home.code}.", report())
        }
        steps += ReportStep("Load page", true, "HTTP ${home.code}")

        // The server never answers with the part behind the '#', where some sites keep the address of the page.
        val homeUrl = if (PageAddress.isRoute(url)) url else home.finalUrl
        var doc = Jsoup.parse(home.body, homeUrl)
        // KANSHO -->
        // A redirect to an address java.net.URI can't parse used to crash the whole detection.
        val base = runCatching { originOf(home.finalUrl) }.getOrNull()
            ?: return DetectionOutcome.Failed("The site redirected to an address Kanshō can't use.", report())
        val host = runCatching { URI(base).host }.getOrNull().orEmpty()
        if (host.isEmpty()) return DetectionOutcome.Failed("The site redirected to an address Kanshō can't use.", report())
        // <-- KANSHO

        val name = PageAnalyzer.siteName(doc, host)
        val icon = PageAnalyzer.iconUrl(doc)
        steps += ReportStep("Site identity", true, "$name" + (icon?.let { ", icon found" } ?: ", no icon"))

        // Some sites name another of their addresses here, which can be gone by now.
        var search = PageAnalyzer.searchTemplate(doc)?.takeIf { !it.startsWith("http") || PageAddress.sameSite(it, base) }
        var searchSource = if (search != null) "JSON-LD SearchAction or search form" else ""
        if (search == null) {
            PageAnalyzer.openSearchLink(doc)?.let { link ->
                suspendCatching { fetcher.fetch(link) }.getOrNull()?.takeIf { it.code in 200..299 }?.let {
                    search = PageAnalyzer.openSearchTemplate(it.body)
                    searchSource = "OpenSearch"
                }
            }
        }
        steps += if (search != null) {
            ReportStep("Search", true, "$searchSource → $search")
        } else {
            ReportStep("Search", false, "No search found; searching will filter the front page")
        }

        var listing = PageAnalyzer.detectListing(doc)
        var cards = PageAnalyzer.parseListing(doc, listing)
        var rendered = false
        if (listing == null || cards.isEmpty()) {
            // The page may be an empty shell that its JavaScript fills in.
            val html = renderer?.let { r -> suspendCatching { r.render(homeUrl, null) }.getOrNull() }
            if (html != null) {
                rendered = true
                doc = Jsoup.parse(html, homeUrl)
                listing = PageAnalyzer.detectListing(doc)
                cards = PageAnalyzer.parseListing(doc, listing)
            }
        }
        if (listing == null || cards.isEmpty()) {
            steps += ReportStep("Listing", false, "No repeated list of titles found on this page")
            return DetectionOutcome.Failed("Couldn't detect a list of shows or movies on this page.", report())
        }
        steps += ReportStep("Listing", true, "${cards.size} titles via ${listing.item}")
        steps += if (PageAnalyzer.nextPageUrl(doc) != null) {
            ReportStep("Pagination", true, "Next-page link found")
        } else {
            ReportStep("Pagination", false, "No next-page link; only the first page is listed")
        }

        // KANSHO -->
        val found = SectionFinder.find(doc, base)
        val homeUrls = cards.map { it.url }.toSet()
        suspend fun verified(label: String, target: String?, kind: ShowKind? = null): String? {
            // The site builds its pages itself, so what the server sends says nothing. They are looked at on first use.
            if (rendered || target == null || target == homeUrl) return null
            kotlinx.coroutines.delay(pauseMillis)
            val res = suspendCatching { fetcher.fetch(target) }.getOrNull()
            val page = res?.takeIf { it.code in 200..299 && !PageAnalyzer.looksBlocked(it.code, it.body) }
                ?.let { Jsoup.parse(it.body, it.finalUrl) }
            val list = page?.let { p -> kind?.let { KindPage.cards(p, listing, it) } ?: PageAnalyzer.parseListing(p, listing) }.orEmpty()
            // A section page must list shows, and not just be the front page again.
            val ok = list.size >= 3 && list.map { it.url }.toSet() != homeUrls
            steps += ReportStep(label, ok, if (ok) "$target (${list.size} titles)" else "$target did not list shows")
            return target.takeIf { ok }
        }
        val popularUrl = verified("Popular page", found.popular)
        val latestUrl = verified("Latest page", found.latest)
        val trendingUrl = verified("Trending page", found.trending)
        val kinds = SectionFinder.findKinds(doc, base)
        val tvUrl = verified("TV shows page", kinds.tv, ShowKind.Tv)
        val movieUrl = verified("Movies page", kinds.movie, ShowKind.Movie)
        // <-- KANSHO

        // One sample title page, politely after a pause.
        kotlinx.coroutines.delay(pauseMillis)
        val sample = suspendCatching { fetcher.fetch(cards.first().url) }.getOrNull()
        if (sample == null || sample.code !in 200..299) {
            steps += ReportStep("Title page", false, "Couldn't load a sample title page")
        } else if (PageAnalyzer.looksBlocked(sample.code, sample.body)) {
            steps += ReportStep("Title page", false, "Bot check on title pages; pass it in the browser first")
        } else {
            val sdoc = Jsoup.parse(sample.body, sample.finalUrl)
            val meta = PageAnalyzer.pageMeta(sdoc)
            val episodes = PageAnalyzer.detectEpisodes(sdoc)
            val videos = PageAnalyzer.detectVideos(sdoc, sample.body)
            steps += ReportStep("Title page", true, "\"${meta.title}\"" + (meta.type?.let { " ($it)" } ?: ""))
            steps += if (episodes.isNotEmpty()) {
                ReportStep("Episodes", true, "${episodes.size} found on the sample page")
            } else {
                ReportStep("Episodes", false, "None found; treated as a movie / single video")
            }
            steps += when {
                PageAnalyzer.looksDrmProtected(sample.body) -> ReportStep("Video", false, "DRM-protected: use the site's own player")
                videos.any { it.kind != VideoKind.EMBED } -> ReportStep("Video", true, "${videos.first().kind} stream found")
                videos.isNotEmpty() -> ReportStep("Video", false, "Only an embedded player; open it in the browser to play")
                else -> ReportStep("Video", false, "None on the title page; may appear on episode pages")
            }
        }

        return DetectionOutcome.Success(
            SiteConfig(
                id = idFor(host),
                name = name,
                baseUrl = base,
                iconUrl = icon,
                searchTemplate = search,
                listingUrl = homeUrl,
                listing = listing,
                report = report(),
                // KANSHO -->
                popularUrl = popularUrl,
                latestUrl = latestUrl,
                trendingUrl = trendingUrl,
                tvUrl = tvUrl,
                movieUrl = movieUrl,
                kindsChecked = !rendered,
                // <-- KANSHO
            ),
        )
    }

    companion object {
        fun normaliseUrl(input: String): String? {
            val t = input.trim()
            if (t.isEmpty() || t.contains(' ')) return null
            val withScheme = if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
            val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
            if (uri.host.isNullOrBlank() || !uri.host.contains('.')) return null
            return withScheme
        }

        fun originOf(url: String): String {
            val u = URI(url)
            return "${u.scheme}://${u.authority}"
        }

        /** Stable per host so re-adding a site keeps its library entries. Sign bit cleared like extension IDs. */
        fun idFor(host: String): Long {
            val bytes = MessageDigest.getInstance("MD5").digest("kansho-web/${host.removePrefix("www.").lowercase()}".toByteArray())
            return (0..7).map { bytes[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE
        }
    }
}
// <-- KANSHO
