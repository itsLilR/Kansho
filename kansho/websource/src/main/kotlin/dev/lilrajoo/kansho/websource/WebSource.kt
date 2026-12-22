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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private suspend fun loadRendered(url: String, waitFor: String?, hint: String? = null): org.jsoup.nodes.Document {
        val raw = load(url)
        val hasContent = if (waitFor != null) runCatching { raw.select(waitFor).isNotEmpty() }.getOrDefault(false) else !looksLikeShell(raw)
        if (hasContent || renderer == null) return raw
        val html = renderer.render(url, waitFor ?: hint) ?: return raw
        return Jsoup.parse(html, url)
    }
    // <-- KANSHO

    // KANSHO -->
    /** What is known about where the site keeps its shows and movies. */
    private data class Lists(val tv: String?, val movie: String?, val tvAddress: String?, val movieAddress: String?) {
        fun url(kind: ShowKind) = if (kind == ShowKind.Tv) tv else movie
        fun address(kind: ShowKind) = if (kind == ShowKind.Tv) tvAddress else movieAddress
    }

    @Volatile private var lists: Lists? =
        if (config.kindsVersion >= KINDS_VERSION) Lists(config.tvUrl, config.movieUrl, config.tvAddress, config.movieAddress) else null
    private val listsLock = Mutex()

    @Volatile private var searchTemplate: String? = config.searchTemplate

    /** The site's TV and movie lists. Sites saved before this finder existed are looked at once, on first use. */
    private suspend fun lists(): Lists = lists ?: listsLock.withLock {
        lists ?: suspendCatching { findLists() }.getOrNull()?.also { lists = it } ?: Lists(config.tvUrl, config.movieUrl, null, null)
    }

    /** Remembers what was found, on top of the saved site. */
    private fun remember(found: Lists?) {
        // Without a TMDB key the ids couldn't be checked: look again once there is one.
        val complete = found != null && (fallback?.available == true || (found.tv == null && found.movie == null))
        onConfigUpdated?.invoke(
            config.copy(
                tvUrl = found?.tv ?: config.tvUrl,
                movieUrl = found?.movie ?: config.movieUrl,
                tvAddress = found?.tvAddress,
                movieAddress = found?.movieAddress,
                kindsChecked = true,
                kindsVersion = if (complete) KINDS_VERSION else 0,
                searchTemplate = searchTemplate,
            ),
        )
    }

    private suspend fun findLists(): Lists {
        val home = loadRendered(config.listingUrl, config.taught?.show)
        val nav = SectionFinder.findKinds(home, baseUrl)
        val catalogue = fallback?.takeIf { it.available }
        suspend fun look(url: String?, kind: ShowKind): Pair<String?, String?> {
            if (url == null) return null to null
            val cards = suspendCatching { kindCards(url, kind, 1).cards }.getOrDefault(emptyList())
            if (cards.size < 3) return null to null
            val address = TitleAddress.learn(cards.map { it.url }) ?: return url to null
            if (catalogue == null) return url to null
            // The ids could be the site's own: they must name the same titles on TMDB.
            val same = cards.mapNotNull { c -> TitleAddress.parts(c.url)?.let { c to it.id } }.take(5).count { (c, id) ->
                TitleAddress.matches(c, suspendCatching { catalogue.namesOf(id, kind) }.getOrDefault(emptyList()))
            }
            return url to address.takeIf { same >= 3 }
        }
        val (tv, tvAddress) = look(nav.tv ?: config.tvUrl, ShowKind.Tv)
        val (movie, movieAddress) = look(nav.movie ?: config.movieUrl, ShowKind.Movie)
        return Lists(tv, movie, tvAddress, movieAddress).also(::remember)
    }

    /** [grows]: the page is built by JavaScript and may list more when scrolled. */
    private class KindCards(val cards: List<Card>, val doc: org.jsoup.nodes.Document, val grows: Boolean)

    private suspend fun kindCards(url: String, kind: ShowKind, page: Int): KindCards {
        val raw = load(url)
        val plain = KindPage.cards(raw, config.listing, kind)
        if (plain.size >= 3 || renderer == null) return KindCards(plain, raw, false)
        val html = renderer.render(url, null, page * LINKS_PER_PAGE) ?: return KindCards(plain, raw, false)
        val doc = Jsoup.parse(html, url)
        return KindCards(KindPage.cards(doc, config.listing, kind), doc, true)
    }

    /** How many titles of a growing page were already given out, by "url#page". */
    private val given = ConcurrentHashMap<String, Int>()

    /** One page of the site's TV shows or movies; null when the site has no list for them. */
    private suspend fun kindPage(kind: ShowKind, page: Int, sort: CatalogSort = CatalogSort.Popular, genre: String? = null): AnimesPage? {
        val l = lists()
        val address = l.address(kind)
        if (address != null) {
            val found = suspendCatching { fallback?.takeIf { it.available }?.catalog(kind, page, sort, genre) }.getOrNull()
            if (found != null) return AnimesPage(found.titles.map { it.toAnime(address) }, found.hasNext)
        }
        val first = l.url(kind) ?: return null
        val key = "kindlist:$kind"
        val url = if (page <= 1) first else nextPages["$key#$page"] ?: first
        val list = kindCards(url, kind, if (url == first) page else 1)
        val next = PageAnalyzer.nextPageUrl(list.doc) ?: ListPaging.nextUrl(list.doc, url, page)
        if (next != null && next != url) {
            nextPages["$key#${page + 1}"] = next
            return AnimesPage(toAnimes(list.cards), true)
        }
        if (!list.grows) return AnimesPage(if (page > 1 && url == first) emptyList() else toAnimes(list.cards), false)
        val before = if (page <= 1) 0 else given["$first#${page - 1}"] ?: 0
        given["$first#$page"] = list.cards.size
        val more = list.cards.drop(before)
        return AnimesPage(toAnimes(more), more.size >= 12 && page < MAX_SCROLL_PAGES)
    }

    /** Shows and movies in turn: what an added site opens with, instead of its home page's rows. */
    private suspend fun mixedPage(page: Int, sort: CatalogSort = CatalogSort.Popular, genre: String? = null): AnimesPage? {
        val l = lists()
        if (l.tv == null || l.movie == null) return null
        val (tv, movies) = coroutineScope {
            val a = async { suspendCatching { kindPage(ShowKind.Tv, page, sort, genre) }.getOrNull() }
            val b = async { suspendCatching { kindPage(ShowKind.Movie, page, sort, genre) }.getOrNull() }
            a.await() to b.await()
        }
        val x = tv?.animes.orEmpty()
        val y = movies?.animes.orEmpty()
        val mixed = (0 until maxOf(x.size, y.size)).flatMap { listOfNotNull(x.getOrNull(it), y.getOrNull(it)) }
        if (mixed.isEmpty() && page <= 1 && genre == null) return null
        return AnimesPage(mixed, tv?.hasNextPage == true || movies?.hasNextPage == true)
    }

    private fun CatalogTitle.toAnime(address: String): SAnime {
        val t = this
        return SAnime.create().apply {
            url = TitleAddress.fill(address, t)
            title = t.title
            thumbnail_url = t.poster
        }
    }

    /** Sites that build their search page with JavaScript don't say where it is: try the usual addresses with a known title. */
    private suspend fun findSearch(): String? {
        searchTemplate?.let { return it }
        val l = lists()
        val kind = if (l.movie != null) ShowKind.Movie else ShowKind.Tv
        val some = suspendCatching {
            l.url(kind)?.let { kindCards(it, kind, 1).cards }
                ?: PageAnalyzer.parseListing(loadRendered(config.listingUrl, config.taught?.show), config.listing)
        }.getOrNull().orEmpty()
        val known = some.firstOrNull { it.title.length in 3..40 } ?: return null
        for (path in SEARCH_PATHS) {
            val template = baseUrl + path
            val url = PageAnalyzer.fillTemplate(template, TitleCleaner.clean(known.title, config.name))
            val cards = suspendCatching { searchCards(url) }.getOrDefault(emptyList())
            // The title must come up near the top without everything else, or it's just the usual page again.
            val others = some.drop(1).take(12).count { o -> cards.any { it.url == o.url } }
            if (cards.take(5).any { it.url == known.url } && others < 6) {
                searchTemplate = template
                remember(lists)
                return template
            }
        }
        return null
    }

    /** Results mix shows and movies, so the layout learned from the home page may not fit them. */
    private suspend fun searchCards(url: String, loaded: org.jsoup.nodes.Document? = null): List<Card> {
        fun read(doc: org.jsoup.nodes.Document) = KindPage.results(doc, config.listing)
        val raw = loaded ?: load(url)
        val plain = read(raw)
        if (plain.isNotEmpty() || !looksLikeShell(raw) || renderer == null) return plain
        return renderer.render(url, null, LINKS_PER_PAGE)?.let { read(Jsoup.parse(it, url)) }.orEmpty()
    }
    // <-- KANSHO

    private suspend fun listingPage(key: String, page: Int, firstUrl: String, filterQuery: String? = null, kind: ShowKind? = null, loaded: org.jsoup.nodes.Document? = null): AnimesPage {
        val url = if (page <= 1) firstUrl else nextPages["$key#$page"] ?: return AnimesPage(emptyList(), false)
        val doc = loaded ?: loadRendered(url, config.taught?.show) // KANSHO
        val next = PageAnalyzer.nextPageUrl(doc) ?: ListPaging.nextUrl(doc, url, page) // KANSHO
        if (next != null && next != url) nextPages["$key#${page + 1}"] = next
        var cards = PageAnalyzer.parseListing(doc, config.listing ?: PageAnalyzer.detectListing(doc))
        // KANSHO: the site changed its layout since it was taught: find the list again rather than show nothing
        if (cards.isEmpty() && config.listing != null) cards = PageAnalyzer.parseListing(doc, PageAnalyzer.detectListing(doc))
        if (filterQuery != null) cards = cards.filter { it.title.contains(filterQuery, ignoreCase = true) }
        if (kind != null) cards = cards.filter { ShowKind.of(it.url) == kind } // KANSHO
        return AnimesPage(toAnimes(cards), next != null && next != url)
    }

    private suspend fun toAnimes(cards: List<Card>): List<SAnime> {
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
        return cards.mapIndexed { i, c ->
            SAnime.create().apply {
                this.url = c.url
                title = TitleCleaner.clean(c.title, config.name) // KANSHO
                thumbnail_url = posters[i] ?: c.thumbnail // KANSHO
            }
        }
    }

    // KANSHO -->
    /** The user added the site itself rather than one of its lists. */
    private val addedHome = config.listingUrl.substringAfter("://").matches(Regex("[^/]+/?|[^/]+/(home|index[^/]*)/?"))

    override suspend fun getPopularAnime(page: Int): AnimesPage =
        (if (addedHome) suspendCatching { mixedPage(page) }.getOrNull() else null)
            ?: listingPage("popular", page, config.popularUrl ?: config.listingUrl)
    // <-- KANSHO

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        // KANSHO -->
        if (query.isBlank()) {
            val kind = (filters.firstOrNull { it is KindFilter } as? KindFilter)?.kind()
            val sort = (filters.firstOrNull { it is SortFilter } as? SortFilter)?.sort() ?: CatalogSort.Popular
            val genre = (filters.firstOrNull { it is GenreFilter } as? GenreFilter)?.genre()
            if (kind != null) {
                // The site's own full list for this kind; else the shared list filtered by address.
                return kindPage(kind, page, sort, genre)
                    ?: listingPage("kind:$kind", page, config.popularUrl ?: config.listingUrl, kind = kind)
            }
            if (sort != CatalogSort.Popular || genre != null) mixedPage(page, sort, genre)?.let { return it }
            val choice = (filters.firstOrNull { it is BrowseFilter } as? BrowseFilter)?.selected()
            when (choice) {
                BrowseChoice.TRENDING -> return config.trendingUrl?.let { listingPage("trending", page, it) }
                    ?: fallbackPage(FallbackKind.Trending, page)
                BrowseChoice.TMDB_POPULAR -> return fallbackPage(FallbackKind.Popular, page)
                BrowseChoice.SITE_POPULAR -> return listingPage("popular", page, config.popularUrl ?: config.listingUrl)
                BrowseChoice.HOME -> return listingPage("home", page, config.listingUrl)
                else -> return getPopularAnime(page)
            }
        }
        val wanted = (filters.firstOrNull { it is KindFilter } as? KindFilter)?.kind()
        val l = lists()
        if (l.tvAddress != null || l.movieAddress != null) {
            val found = suspendCatching { fallback?.takeIf { it.available }?.find(query) }.getOrNull()
            if (found != null) {
                val hits = if (page > 1) emptyList() else found.filter { wanted == null || it.kind == wanted }
                return AnimesPage(hits.mapNotNull { t -> l.address(t.kind)?.let { t.toAnime(it) } }, false)
            }
        }
        // <-- KANSHO
        val tpl = findSearch()
            ?: return listingPage("filter:$query", page, config.listingUrl, filterQuery = query)
        val url = PageAnalyzer.fillTemplate(tpl, query).let { if (it.startsWith("http")) it else baseUrl + it }
        // KANSHO -->
        // A page filled in by JavaScript shows its menu long before the results, so it needs the patient reader.
        val raw = if (page > 1) null else load(url)
        if (config.searchTemplate == null || (raw != null && looksLikeShell(raw))) {
            val cards = if (raw == null) emptyList() else searchCards(url, raw).filter { wanted == null || ShowKind.of(it.url) == wanted }
            return AnimesPage(toAnimes(cards), false)
        }
        // <-- KANSHO
        return listingPage("search:$query", page, url, kind = wanted, loaded = raw)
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
        SITE_POPULAR("The site's popular page"),
        HOME("The site's home page"),
    }

    /** Only the choices that work for this site are offered. */
    override fun getFilterList(): AnimeFilterList {
        val choices = buildList {
            add(BrowseChoice.DEFAULT)
            if (config.trendingUrl != null || fallback?.available == true) add(BrowseChoice.TRENDING)
            if (addedHome && lists?.tv != null && lists?.movie != null) {
                if (config.popularUrl != null) add(BrowseChoice.SITE_POPULAR)
                add(BrowseChoice.HOME)
            }
            if (config.popularUrl == null && fallback?.available == true) add(BrowseChoice.TMDB_POPULAR)
        }
        return AnimeFilterList(
            buildList {
                if (choices.size > 1) add(BrowseFilter(choices))
                add(KindFilter())
                if (fallback?.available == true && (lists?.tvAddress != null || lists?.movieAddress != null)) {
                    add(SortFilter())
                    add(GenreFilter())
                }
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
        val doc = titlePage(anime.url) // KANSHO
        val meta = PageAnalyzer.pageMeta(doc)
        return anime.copy().apply {
            // KANSHO: single-page sites keep the site's own name/image on every page; keep the card's then
            val generic = isSiteName(meta.title)
            // "Some Show (2008) Season 1 - Watch Free" says less than the card's "Some Show" did.
            val known = anime.title.isNotBlank() && meta.title?.startsWith(anime.title, ignoreCase = true) == true
            if (!generic && !known) meta.title?.let { title = TitleCleaner.clean(it, config.name).take(200) }
            val slogan = meta.description?.let { d ->
                d.contains(config.name.substringBefore('.'), ignoreCase = true) && !d.contains(anime.title, ignoreCase = true)
            } == true
            description = if (generic || slogan) anime.description else meta.description
            if (!generic || anime.thumbnail_url.isNullOrBlank()) meta.image?.let { thumbnail_url = it }
            genre = meta.genres.takeIf { it.isNotEmpty() }?.joinToString(", ")
            status = SAnime.UNKNOWN
            fetch_type = FetchType.Episodes
            initialized = true
        }
    }

    // KANSHO -->
    /** The menu is there long before the episodes are, so wait for a link that belongs to this title. */
    private suspend fun titlePage(url: String) = loadRendered(url, config.taught?.episode, TitleAddress.ownLinks(url))

    /** Every season of a title addressed by TMDB id; the page itself usually lists only the season that is open. */
    private suspend fun allEpisodes(url: String, doc: org.jsoup.nodes.Document): List<EpisodeLink>? {
        val prefix = lists?.tvAddress?.substringBefore("{id}") ?: return null
        val id = TitleAddress.parts(url)?.takeIf { it.prefix == prefix }?.id ?: return null
        val address = PageAnalyzer.episodeAddress(doc, id) ?: return null
        val episodes = suspendCatching { fallback?.takeIf { it.available }?.episodes(id) }.getOrNull().orEmpty().ifEmpty { return null }
        val several = episodes.map { it.season }.toSet().size > 1
        return episodes.map { e ->
            val plain = "Episode ${e.number}"
            EpisodeLink(
                url = address.replace("{season}", e.season.toString()).replace("{episode}", e.number.toString()),
                name = if (e.name.isNullOrBlank() || e.name.equals(plain, true)) plain else "$plain · ${e.name}",
                number = e.number.toFloat(),
                season = e.season.takeIf { several },
            )
        }.sortedWith(compareByDescending<EpisodeLink> { it.season ?: 0 }.thenByDescending { it.number })
    }
    // <-- KANSHO

    override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> {
        val doc = titlePage(anime.url) // KANSHO
        val eps = allEpisodes(anime.url, doc) ?: PageAnalyzer.detectEpisodes(doc, config.taught?.episode) // KANSHO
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

        // KANSHO -->
        /** Raise when the list finder gets better, so saved sites are looked at again. */
        private const val KINDS_VERSION = 2
        private const val LINKS_PER_PAGE = 50
        private const val MAX_SCROLL_PAGES = 8
        private val SEARCH_PATHS =
            listOf("/search?q={query}", "/search/{query}", "/?s={query}", "/search?query={query}", "/search?keyword={query}")
        // <-- KANSHO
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

/** For sites whose titles are addressed by TMDB id. */
class SortFilter : AnimeFilter.Select<String>("Sort", CatalogSort.entries.map { it.label }.toTypedArray()) {
    fun sort(): CatalogSort = CatalogSort.entries[state.coerceIn(0, CatalogSort.entries.lastIndex)]
}

class GenreFilter : AnimeFilter.Select<String>("Genre", (listOf("Any") + CatalogGenres.names).toTypedArray()) {
    fun genre(): String? = if (state <= 0) null else CatalogGenres.names.getOrNull(state - 1)
}
// <-- KANSHO
