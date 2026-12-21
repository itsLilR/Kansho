package dev.lilrajoo.kansho.websource

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.GET
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withPermit
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import java.util.concurrent.ConcurrentHashMap

// KANSHO -->
/**
 * One built-in source class that speaks the extension API, configured per site by [SiteConfig].
 * Because it is an ordinary [AnimeHttpSource], library, search, feeds, history and backups work unchanged.
 */
class WebSource(
    val config: SiteConfig,
    private val httpClient: OkHttpClient,
    // KANSHO -->
    private val fallback: ListFallback? = null,
    private val renderer: PageRenderer? = null,
    /** Called with the updated config when the TV / movie lists of an older saved site were found. */
    private val onConfigUpdated: ((SiteConfig) -> Unit)? = null,
    // <-- KANSHO
) : AnimeHttpSource() {

    override val name: String = config.name
    override val lang: String = WEBSITE_LANG
    override val baseUrl: String = config.baseUrl
    override val supportsLatest: Boolean = config.latestUrl != null
    override val id: Long = config.id
    override val client: OkHttpClient get() = httpClient

    /** Next-page URLs discovered while paging: "key#page" → url. Paging is sequential, so this is enough. */
    private val nextPages = ConcurrentHashMap<String, String>()

    private fun requestFor(url: String): Request = GET(url, headers)

    // KANSHO -->
    // The calls below are blocking OkHttp; run them on IO so a caller on the main thread can't hit NetworkOnMainThread.
    private suspend fun load(url: String): org.jsoup.nodes.Document = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        client.newCall(requestFor(url)).execute().use { resp ->
            val body = resp.body.string()
            if (PageAnalyzer.looksBlocked(resp.code, body)) {
                throw WebSourceException("${config.name} shows a bot check. Open it in the browser, pass the check yourself, then try again.")
            }
            if (!resp.isSuccessful) throw WebSourceException("${config.name} answered HTTP ${resp.code}")
            Jsoup.parse(body, resp.request.url.toString())
        }
    }
    // <-- KANSHO

    // KANSHO -->
    /** Fewer than this many links means the page is an empty shell its JavaScript fills in. */
    private fun isSiteName(t: String?): Boolean {
        if (t.isNullOrBlank()) return true
        val n = t.lowercase().filter { it.isLetterOrDigit() }
        val site = config.name.lowercase().substringBefore('.').filter { it.isLetterOrDigit() }
        return site.isNotEmpty() && (n == site || (n.startsWith(site) && TitleCleaner.clean(t, config.name).isBlank()))
    }

    private fun looksLikeShell(doc: org.jsoup.nodes.Document) = doc.select("a[href]").size < 8

    /** The page as a browser would show it: raw HTML when that has content, else rendered with JavaScript. */
    private suspend fun loadRendered(url: String, waitFor: String?): org.jsoup.nodes.Document {
        val raw = load(url)
        val hasContent = if (waitFor != null) runCatching { raw.select(waitFor).isNotEmpty() }.getOrDefault(false) else !looksLikeShell(raw)
        if (hasContent || renderer == null) return raw
        val html = renderer.render(url, waitFor) ?: return raw
        return Jsoup.parse(html, url)
    }
    // <-- KANSHO

    // KANSHO -->
    @Volatile private var kinds: KindLists? = if (config.kindsChecked) KindLists(config.tvUrl, config.movieUrl) else null

    /** The site's full list page for [kind]. Sites saved before these existed are looked at once, on first use. */
    private suspend fun kindListUrl(kind: ShowKind): String? {
        val k = kinds ?: detectKinds().also { kinds = it }
        return if (kind == ShowKind.Tv) k.tv else k.movie
    }

    private suspend fun detectKinds(): KindLists {
        val found = suspendCatching {
            val home = loadRendered(config.listingUrl, config.taught?.show)
            val raw = SectionFinder.findKinds(home, baseUrl)
            suspend fun ok(u: String?): String? = u?.takeIf {
                suspendCatching { PageAnalyzer.parseListing(loadRendered(it, config.taught?.show), config.listing).size >= 3 }.getOrDefault(false)
            }
            KindLists(ok(raw.tv), ok(raw.movie))
        }.getOrNull() ?: return KindLists() // couldn't load: don't remember it, try again next time
        onConfigUpdated?.invoke(config.copy(tvUrl = found.tv, movieUrl = found.movie, kindsChecked = true))
        return found
    }
    // <-- KANSHO

    private suspend fun listingPage(key: String, page: Int, firstUrl: String, filterQuery: String? = null, kind: ShowKind? = null): AnimesPage {
        val url = if (page <= 1) firstUrl else nextPages["$key#$page"] ?: return AnimesPage(emptyList(), false)
        val doc = loadRendered(url, config.taught?.show) // KANSHO
        val next = PageAnalyzer.nextPageUrl(doc) ?: ListPaging.nextUrl(doc, url, page) // KANSHO
        if (next != null && next != url) nextPages["$key#${page + 1}"] = next
        var cards = PageAnalyzer.parseListing(doc, config.listing ?: PageAnalyzer.detectListing(doc))
        // KANSHO: the site changed its layout since it was taught: find the list again rather than show nothing
        if (cards.isEmpty() && config.listing != null) cards = PageAnalyzer.parseListing(doc, PageAnalyzer.detectListing(doc))
        if (filterQuery != null) cards = cards.filter { it.title.contains(filterQuery, ignoreCase = true) }
        if (kind != null) cards = cards.filter { ShowKind.of(it.url) == kind } // KANSHO
        // KANSHO -->
        // TMDB posters when there's a key: many sites' own images need the site's cookies or lazy-load, so they show blank.
        val fb = fallback?.takeIf { it.available }
        val posters: List<String?> = if (fb == null) {
            cards.map { null }
        } else {
            kotlinx.coroutines.coroutineScope {
                val gate = kotlinx.coroutines.sync.Semaphore(6)
                cards.map { c ->
                    async { gate.withPermit { runCatching { fb.poster(TitleCleaner.clean(c.title, config.name)) }.getOrNull() } }
                }.map { it.await() }
            }
        }
        // <-- KANSHO
        return AnimesPage(
            cards.mapIndexed { i, c ->
                SAnime.create().apply {
                    this.url = c.url
                    title = TitleCleaner.clean(c.title, config.name) // KANSHO
                    thumbnail_url = posters[i] ?: c.thumbnail // KANSHO
                }
            },
            next != null && next != url,
        )
    }

    override suspend fun getPopularAnime(page: Int): AnimesPage = listingPage("popular", page, config.popularUrl ?: config.listingUrl)

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        // KANSHO -->
        if (query.isBlank()) {
            (filters.firstOrNull { it is KindFilter } as? KindFilter)?.kind()?.let { kind ->
                // KANSHO -->
                // The site's own full list for this kind, paged; else the shared list filtered by address.
                kindListUrl(kind)?.let { return listingPage("kindlist:$kind", page, it) }
                // <-- KANSHO
                return listingPage("kind:$kind", page, config.popularUrl ?: config.listingUrl, kind = kind)
            }
            val choice = (filters.firstOrNull { it is BrowseFilter } as? BrowseFilter)?.selected()
            when (choice) {
                BrowseChoice.TRENDING -> return config.trendingUrl?.let { listingPage("trending", page, it) }
                    ?: fallbackPage(FallbackKind.Trending, page)
                BrowseChoice.TMDB_POPULAR -> return fallbackPage(FallbackKind.Popular, page)
                else -> {}
            }
        }
        // <-- KANSHO
        val tpl = config.searchTemplate
            ?: return listingPage("filter:$query", page, config.listingUrl, filterQuery = query)
        val url = PageAnalyzer.fillTemplate(tpl, query).let { if (it.startsWith("http")) it else baseUrl + it }
        return listingPage("search:$query", page, url)
    }

    // KANSHO -->
    override suspend fun getLatestUpdates(page: Int): AnimesPage =
        config.latestUrl?.let { listingPage("latest", page, it) } ?: getPopularAnime(page)

    private inner class BrowseFilter(private val choices: List<BrowseChoice>) :
        AnimeFilter.Select<String>("Browse", choices.map { it.label }.toTypedArray()) {
        fun selected(): BrowseChoice = choices[state.coerceIn(0, choices.lastIndex)]
    }

    private enum class BrowseChoice(val label: String) {
        DEFAULT("Default"),
        TRENDING("Trending"),
        TMDB_POPULAR("Popular (TMDB)"),
    }

    /** Only the choices that work for this site are offered. */
    override fun getFilterList(): AnimeFilterList {
        val choices = buildList {
            add(BrowseChoice.DEFAULT)
            if (config.trendingUrl != null || fallback?.available == true) add(BrowseChoice.TRENDING)
            if (config.popularUrl == null && fallback?.available == true) add(BrowseChoice.TMDB_POPULAR)
        }
        return AnimeFilterList(
            buildList {
                if (choices.size > 1) add(BrowseFilter(choices))
                add(KindFilter())
            },
        )
    }

    /** TMDB's list, kept to titles this site actually has (found by searching the site). */
    private suspend fun fallbackPage(kind: FallbackKind, page: Int): AnimesPage {
        val source = fallback?.takeIf { it.available } ?: return AnimesPage(emptyList(), false)
        val titles = source.titles(kind, page)
        val tpl = config.searchTemplate ?: return AnimesPage(emptyList(), false)
        val found = LinkedHashMap<String, SAnime>()
        for (title in titles.take(FALLBACK_LOOKUPS)) {
            val url = PageAnalyzer.fillTemplate(tpl, title).let { if (it.startsWith("http")) it else baseUrl + it }
            val cards: List<Card> = suspendCatching { PageAnalyzer.parseListing(loadRendered(url, config.taught?.show), config.listing) }
                .getOrDefault(emptyList())
            FallbackMatcher.pick(title, cards)?.let { c ->
                found.getOrPut(c.url) {
                    SAnime.create().apply {
                        this.url = c.url
                        this.title = TitleCleaner.clean(c.title, config.name)
                        thumbnail_url = c.thumbnail
                    }
                }
            }
            kotlinx.coroutines.delay(300)
        }
        return AnimesPage(found.values.toList(), titles.isNotEmpty())
    }
    // <-- KANSHO

    override suspend fun getAnimeDetails(anime: SAnime): SAnime {
        val doc = loadRendered(anime.url, config.taught?.episode) // KANSHO
        val meta = PageAnalyzer.pageMeta(doc)
        return anime.copy().apply {
            // KANSHO: single-page sites keep the site's own name/image on every page; keep the card's then
            val generic = isSiteName(meta.title)
            if (!generic) meta.title?.let { title = TitleCleaner.clean(it, config.name).take(200) }
            description = if (generic) anime.description else meta.description
            if (!generic || anime.thumbnail_url.isNullOrBlank()) meta.image?.let { thumbnail_url = it }
            genre = meta.genres.takeIf { it.isNotEmpty() }?.joinToString(", ")
            status = SAnime.UNKNOWN
            fetch_type = FetchType.Episodes
            initialized = true
        }
    }

    override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> {
        val doc = loadRendered(anime.url, config.taught?.episode) // KANSHO
        val eps = PageAnalyzer.detectEpisodes(doc, config.taught?.episode)
        if (eps.isEmpty()) {
            // A movie or single video: the page itself is the one episode.
            return listOf(
                SEpisode.create().apply {
                    url = anime.url
                    name = PageAnalyzer.pageMeta(doc).title?.takeUnless { isSiteName(it) } ?: anime.title // KANSHO
                    episode_number = 1f
                },
            )
        }
        val multi = PageAnalyzer.isMultiSeason(eps)
        return eps.map { e ->
            SEpisode.create().apply {
                url = e.url
                // Several seasons: prefix the name and fold the season into the number so numbers stay unique.
                name = if (multi && e.season != null && PageAnalyzer.seasonOf(e.name) == null && !e.name.contains(Regex("(?i)\\bs0*${e.season}\\s*e"))) "S${e.season} · ${e.name}" else e.name
                episode_number = if (multi) (e.season ?: 0) * 10000f + e.number else e.number
            }
        }
    }

    override suspend fun getSeasonList(anime: SAnime): List<SAnime> = emptyList()

    override suspend fun getVideoList(episode: SEpisode): List<Video> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        // KANSHO
        val url = episode.url
        client.newCall(requestFor(url)).execute().use { resp ->
            val body = resp.body.string()
            if (PageAnalyzer.looksBlocked(resp.code, body)) {
                throw WebSourceException("${config.name} shows a bot check. Open it in the browser and pass it yourself.")
            }
            if (PageAnalyzer.looksDrmProtected(body)) {
                throw WebSourceException("This video is DRM-protected. Kanshō can't play it; use the site's own player in the browser.")
            }
            val doc = Jsoup.parse(body, resp.request.url.toString())
            val playHeaders = Headers.Builder().addAll(headers).add("Referer", url).build()
            val direct = PageAnalyzer.detectVideos(doc, body, config.taught?.video).filter { it.kind != VideoKind.EMBED }
            if (direct.isEmpty()) {
                throw WebSourceException("No directly playable video found on this page. Open it in the browser to watch it there.")
            }
            direct.mapIndexed { i, v ->
                Video(
                    videoUrl = v.url,
                    videoTitle = listOf(v.kind.name, v.label).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Video ${i + 1}" },
                    headers = playHeaders,
                    preferred = i == 0,
                    initialized = true,
                )
            }
        }
    }

    // The request/parse pairs below are only used by the RxJava fallbacks, which this source overrides above.
    override fun popularAnimeRequest(page: Int): Request = requestFor(config.listingUrl)
    override fun popularAnimeParse(response: Response): AnimesPage = throw UnsupportedOperationException()
    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request = requestFor(config.listingUrl)
    override fun searchAnimeParse(response: Response): AnimesPage = throw UnsupportedOperationException()
    override fun latestUpdatesRequest(page: Int): Request = requestFor(config.listingUrl)
    override fun latestUpdatesParse(response: Response): AnimesPage = throw UnsupportedOperationException()
    override fun animeDetailsParse(response: Response): SAnime = throw UnsupportedOperationException()
    override fun episodeListParse(response: Response): List<SEpisode> = throw UnsupportedOperationException()
    override fun episodeVideoParse(response: Response): SEpisode = throw UnsupportedOperationException()
    override fun seasonListParse(response: Response): List<SAnime> = emptyList()
    override fun hosterListParse(response: Response): List<Hoster> = throw UnsupportedOperationException()
    override fun videoListParse(response: Response, hoster: Hoster): List<Video> = throw UnsupportedOperationException()
    override fun videoListParse(response: Response): List<Video> = throw UnsupportedOperationException()
    override fun videoUrlParse(response: Response): String = throw UnsupportedOperationException()

    companion object {
        /** Pseudo-language that groups website sources in Browse under "Websites". */
        const val WEBSITE_LANG = "kansho-web"
        private const val FALLBACK_LOOKUPS = 12 // KANSHO
    }
}

class WebSourceException(message: String) : Exception(message)
// <-- KANSHO

// KANSHO -->
/** TV show or movie, guessed from a card's address ("/movie/…", "/tv/…", "/series/…"). */
enum class ShowKind {
    Tv,
    Movie,
    ;

    companion object {
        private val movie = Regex("""(?i)/(movies?|films?|watch-movie)(/|-|$)|-movie(/|$)""")
        private val tv = Regex("""(?i)/(tv|tv-?shows?|tv-?series|series|shows?|seasons?|episodes?|drama|anime)(/|-|$)""")

        fun of(url: String): ShowKind? = when {
            movie.containsMatchIn(url) -> Movie
            tv.containsMatchIn(url) -> Tv
            else -> null
        }
    }
}

/** The "TV shows / Movies" choice; the browse screen shows it as two chips beside Popular. */
class KindFilter : AnimeFilter.Select<String>("Type", arrayOf("All", "TV shows", "Movies")) {
    fun kind(): ShowKind? = when (state) {
        1 -> ShowKind.Tv
        2 -> ShowKind.Movie
        else -> null
    }
}
// <-- KANSHO
