package dev.lilrajoo.kansho.websource

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Hoster.Companion.toHosterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.GET
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import java.io.IOException
import java.net.UnknownHostException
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
    private val saved: ListCache? = null,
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
    private suspend fun load(url: String): org.jsoup.nodes.Document = pageLocks.getOrPut(url) { Mutex() }.withLock {
        // A title's details and episodes read the same page, one right after the other.
        val page = pages[url]?.takeIf { System.currentTimeMillis() - it.at < PAGE_MS } ?: fetch(url).also { page ->
            pages.values.removeAll { System.currentTimeMillis() - it.at >= PAGE_MS }
            if (pages.size < MAX_PAGES) pages[url] = page
        }
        Jsoup.parse(page.body, page.url)
    }

    private class Page(val at: Long, val body: String, val url: String)

    private val pages = ConcurrentHashMap<String, Page>()
    private val pageLocks = ConcurrentHashMap<String, Mutex>()

    private suspend fun fetch(url: String): Page = try {
        request(url)
    } catch (e: IOException) {
        // Being offline and unknown addresses have their own messages.
        if (e is UnknownHostException) throw e
        throw WebSourceException(SiteProblems.unreachable(config.name, e), e)
    }

    private suspend fun request(url: String): Page = kotlinx.coroutines.withContext(Dispatchers.IO) {
        client.newCall(requestFor(url)).execute().use { resp ->
            val body = resp.body.string()
            if (PageAnalyzer.isBrowserOnly(body)) throw WebSourceException(SiteProblems.browserOnly(config.name))
            if (PageAnalyzer.looksBlocked(resp.code, body)) {
                throw WebSourceException(SiteProblems.botCheck(config.name))
            }
            if (!resp.isSuccessful) throw WebSourceException(SiteProblems.http(config.name, resp.code))
            Page(System.currentTimeMillis(), body, resp.request.url.toString())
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
    private suspend fun loadRendered(
        url: String,
        waitFor: String?,
        hint: String? = null,
        complete: (org.jsoup.nodes.Document) -> Boolean = { true },
    ): org.jsoup.nodes.Document {
        val (raw, html) = rawOrRendered(url, { it.render(url, waitFor ?: hint) }) { raw ->
            if (waitFor != null) runCatching { raw.select(waitFor).isNotEmpty() }.getOrDefault(false) else !looksLikeShell(raw) && complete(raw)
        }
        return html?.let { Jsoup.parse(it, url) } ?: raw
    }

    /** The site's last page needed JavaScript, so the next one probably does too. */
    @Volatile private var needsRendering = false

    /**
     * The page as sent, and as rendered when what was sent isn't [enough]. Once a site is known to need rendering
     * both start together, so the first request costs no extra time; it's still made because it shows bot checks.
     */
    private suspend fun rawOrRendered(
        url: String,
        render: suspend (PageRenderer) -> String?,
        enough: (org.jsoup.nodes.Document) -> Boolean,
    ): Pair<org.jsoup.nodes.Document, String?> = coroutineScope {
        val early = renderer?.takeIf { needsRendering }?.let { async { render(it) } }
        val raw = load(url)
        // The server answers every address behind a '#' with the same front page.
        if (!PageAddress.isRoute(url) && enough(raw)) {
            early?.cancel()
            needsRendering = false
            return@coroutineScope raw to null
        }
        needsRendering = true
        raw to if (early != null) early.await() else renderer?.let { render(it) }
    }

    /** What makes a saved list of this site still fit: how it is read. Not what was found out about the site since. */
    private val savedId by lazy {
        val read = config.copy(
            report = DetectionReport(),
            searchTemplate = null,
            kindsChecked = false,
            kindsVersion = 0,
            tvUrl = null,
            movieUrl = null,
            tvAddress = null,
            movieAddress = null,
        )
        "$LISTS_VERSION|" + Json.encodeToString(SiteConfig.serializer(), read)
    }

    private val refreshing = ConcurrentHashMap.newKeySet<String>()

    /**
     * A page of one of the site's lists: from the last visit when there is one, else [load]ed. A list older than
     * [freshMs] is loaded again, and when it may be [stale] it is shown right away and that happens in the background.
     */
    private suspend fun remembered(
        key: String,
        page: Int,
        freshMs: Long = FRESH_MS,
        stale: Boolean = true,
        givenKey: String? = null,
        load: suspend () -> AnimesPage?,
    ): AnimesPage? {
        val cache = saved ?: return load()
        val id = "$savedId|${fallback?.available == true}|${fallback?.englishOnly == true}|$key#$page"
        suspend fun loadAndSave(): AnimesPage? = load()?.also { p ->
            if (p.animes.isEmpty()) return@also
            val titles = p.animes.map { SavedTitle(it.url, it.title, it.thumbnail_url) }
            cache.put(id, titles, p.hasNextPage, nextPages["$key#${page + 1}"], givenKey?.let { given[it] })
        }
        val hit = cache.get(id) ?: return loadAndSave()
        if (cache.age(hit) >= freshMs) {
            if (!stale) return loadAndSave()
            if (refreshing.add(id)) {
                background.launch {
                    try {
                        suspendCatching { loadAndSave() }
                    } finally {
                        refreshing.remove(id)
                    }
                }
            }
        }
        // The page after this one is found through what this one left behind.
        hit.next?.let { nextPages.putIfAbsent("$key#${page + 1}", it) }
        if (givenKey != null && hit.given != null) given.putIfAbsent(givenKey, hit.given)
        val animes = hit.titles.map { t ->
            SAnime.create().apply {
                url = t.url
                title = t.title
                thumbnail_url = t.thumbnail
            }
        }
        return AnimesPage(animes, hit.hasNext)
    }
    // <-- KANSHO

    // KANSHO -->
    /** What is known about where the site keeps its shows and movies. */
    private data class Lists(val tv: String?, val movie: String?, val tvAddress: String?, val movieAddress: String?) {
        fun url(kind: ShowKind) = if (kind == ShowKind.Tv) tv else movie
        fun address(kind: ShowKind) = if (kind == ShowKind.Tv) tvAddress else movieAddress
    }

    @Volatile private var lists: Lists? =
        if (config.kindsVersion >= KINDS_VERSION || (config.kindsVersion >= 3 && config.tvAddress != null && config.movieAddress != null)) Lists(config.tvUrl, config.movieUrl, config.tvAddress, config.movieAddress) else null
    private val listsLock = Mutex()

    /** Search addresses behind a '#' that older versions found weren't checked well enough: look again. */
    @Volatile private var searchTemplate: String? =
        config.searchTemplate?.takeIf { !PageAddress.isRoute(it) || config.kindsVersion >= KINDS_VERSION }

    /** The site's TV and movie lists. Sites saved before this finder existed are looked at once, on first use. */
    private suspend fun lists(): Lists = lists ?: listsLock.withLock {
        lists ?: suspendCatching { findLists() }.getOrNull()?.also { lists = it } ?: Lists(config.tvUrl, config.movieUrl, null, null)
    }

    /** Remembers what was found, on top of the saved site. */
    private fun remember(found: Lists?) {
        // Without a TMDB key the ids couldn't be checked: look again once there is one.
        val complete = found != null && (fallback?.available == true || (found.tv == null && found.movie == null && fallback == null))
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
        var nav = SectionFinder.kindCandidates(loadRendered(config.listingUrl, config.taught?.show), baseUrl)
        var menu = config.listingUrl
        // Some sites send their titles first and add the menu afterwards.
        if (nav.tv.isEmpty() && nav.movie.isEmpty() && renderer != null) {
            suspendCatching { renderer.render(menu, null) }.getOrNull()
                ?.let { nav = SectionFinder.kindCandidates(Jsoup.parse(it, menu), baseUrl) }
        }
        // Added from a page without a menu, such as a playing video: the site's front page has one.
        if (nav.tv.isEmpty() && nav.movie.isEmpty() && config.listingUrl.trimEnd('/') != baseUrl.trimEnd('/')) {
            suspendCatching { SectionFinder.kindCandidates(loadRendered(baseUrl, null), baseUrl) }.onSuccess {
                nav = it
                menu = baseUrl
            }
        }
        val catalogue = fallback?.takeIf { it.available }
        /** The ids could be the site's own: they must name the same titles on TMDB. */
        suspend fun named(cards: List<Card>, kind: ShowKind): Boolean = catalogue != null && coroutineScope {
            cards.mapNotNull { c -> TitleAddress.parts(c.url)?.let { c to it.id } }.take(5).map { (c, id) ->
                async { TitleAddress.matches(c, suspendCatching { catalogue.namesOf(id, kind) }.getOrDefault(emptyList())) }
            }.awaitAll().count { it } >= 3
        }
        suspend fun look(url: String?, kind: ShowKind): Pair<String?, String?> {
            if (url == null) return null to null
            val cards = suspendCatching { kindCards(url, kind, 1).cards }.getOrDefault(emptyList())
            if (cards.size < 3) return null to null
            val address = TitleAddress.learn(cards.map { it.url }) ?: return url to null
            return url to address.takeIf { named(cards, kind) }
        }
        /** Without a list page, the titles on the front page show how the site addresses them. */
        suspend fun fromFront(kind: ShowKind): String? {
            if (catalogue == null) return null
            val doc = suspendCatching { loadRendered(menu, null) }.getOrNull() ?: return null
            val cards = PageAnalyzer.parseListing(doc, ListingSelectors("a[href]:has(img)")).filter { ShowKind.of(it.url) == kind }
            return TitleAddress.learn(cards.map { it.url }, least = 3)?.takeIf { named(cards, kind) }
        }
        suspend fun find(candidates: List<String>, known: String?, kind: ShowKind): Pair<String?, String?> {
            for (url in (candidates + listOfNotNull(known)).distinct().take(MAX_CANDIDATES)) {
                look(url, kind).takeIf { it.first != null }?.let { return it }
            }
            // A menu made of buttons: see where the site's own one goes.
            val led = suspendCatching { renderer?.follow(menu, SectionFinder.menuLabel(kind)) }.getOrNull()
            return look(led?.takeIf { PageAddress.sameSite(it, baseUrl) && it !in candidates }, kind)
        }
        val (shows, movies) = coroutineScope {
            val a = async { find(nav.tv, config.tvUrl, ShowKind.Tv) }
            val b = async { find(nav.movie.filter { it != nav.tv.firstOrNull() }, config.movieUrl, ShowKind.Movie) }
            a.await() to b.await()
        }
        val (tv, tvLearned) = shows
        val (movie, movieLearned) = movies
        val tvAddress = tvLearned ?: if (tv == null) fromFront(ShowKind.Tv) else null
        val movieAddress = movieLearned ?: if (movie == null) fromFront(ShowKind.Movie) else null
        return Lists(tv, movie, tvAddress, movieAddress).also(::remember)
    }

    /** [grows]: the page is built by JavaScript and may list more when scrolled. */
    private class KindCards(val cards: List<Card>, val doc: org.jsoup.nodes.Document, val grows: Boolean)

    private suspend fun kindCards(url: String, kind: ShowKind, page: Int): KindCards {
        var plain = emptyList<Card>()
        val (raw, html) = rawOrRendered(url, { it.render(url, null, page * LINKS_PER_PAGE) }) { raw ->
            plain = KindPage.cards(raw, config.listing, kind)
            plain.size >= 3
        }
        if (html == null) return KindCards(plain, raw, false)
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
        return remembered("kindlist:$first", page, givenKey = "$first#$page") { siteKindPage(first, kind, page) }
    }

    private suspend fun siteKindPage(first: String, kind: ShowKind, page: Int): AnimesPage {
        val key = "kindlist:$first"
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
        if ((l.tv ?: l.tvAddress) == null || (l.movie ?: l.movieAddress) == null) return null
        val (tv, movies) = coroutineScope {
            val a = async { suspendCatching { kindPage(ShowKind.Tv, page, sort, genre) } }
            val b = async { suspendCatching { kindPage(ShowKind.Movie, page, sort, genre) } }
            val both = a.await() to b.await()
            // One of the two is still worth showing.
            if (both.first.isFailure && both.second.isFailure) both.first.getOrThrow()
            both.first.getOrNull() to both.second.getOrNull()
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
        val saved = searchTemplate
        val l = lists()
        // With the pages behind a '#', an address without one is only the front page again.
        val routed = PageAddress.isRoute(l.movie ?: l.tv ?: config.listingUrl)
        if (saved != null && (!routed || PageAddress.isRoute(saved))) return saved
        val kind = if (l.movie != null) ShowKind.Movie else ShowKind.Tv
        val some = suspendCatching {
            l.url(kind)?.let { kindCards(it, kind, 1).cards }
                ?: PageAnalyzer.parseListing(loadRendered(config.listingUrl, config.taught?.show), config.listing)
        }.getOrNull().orEmpty()
        val known = some.firstOrNull { it.title.length in 3..40 } ?: return null
        suspend fun works(template: String): Boolean {
            val url = PageAnalyzer.fillTemplate(template, TitleCleaner.clean(known.title, config.name))
            val cards = suspendCatching { searchCards(url) }.getOrDefault(emptyList())
            // The title must come up near the top without everything else, or it's just the usual page again.
            val words = TitleAddress.slug(known.title).split('-').filter { it.length > 3 }.toSet()
            val others = some.filter { o -> o.url != known.url && TitleAddress.slug(o.title).split('-').none { it in words } }.take(12)
            if (cards.take(5).none { it.url == known.url } || others.count { o -> cards.any { it.url == o.url } } >= 2) return false
            // Behind a '#' every address answers: a "not found" page can still carry the front page's titles.
            return !PageAddress.isRoute(url) ||
                suspendCatching { searchCards(PageAnalyzer.fillTemplate(template, "zqxjkvw")) }.getOrDefault(emptyList()).none { it.url == known.url }
        }
        // All at once, but the more usual address still wins.
        val template = coroutineScope {
            val paths = if (PageAddress.isRoute(l.url(kind) ?: config.listingUrl)) SEARCH_PATHS.take(2).map { "/#$it" } else SEARCH_PATHS
            val tries = paths.map { path -> (baseUrl + path).let { it to async { works(it) } } }
            tries.firstOrNull { it.second.await() }?.first.also { tries.forEach { t -> t.second.cancel() } }
        }
        searchTemplate = template
        if (template == null) return null
        remember(lists)
        return template
    }

    /** Results mix shows and movies, so the layout learned from the home page may not fit them. */
    private suspend fun searchCards(url: String, loaded: org.jsoup.nodes.Document? = null): List<Card> {
        fun read(doc: org.jsoup.nodes.Document) = KindPage.results(doc, config.listing)
        val raw = loaded ?: load(url)
        val plain = read(raw)
        val route = PageAddress.isRoute(url)
        if (renderer == null || (!route && (plain.isNotEmpty() || !looksLikeShell(raw)))) return plain
        // Behind a '#' the menu and filters are there long before the results: wait for a title with a picture.
        val html = if (route) renderer.render(url, "main a[href] img, [role=main] a[href] img") else renderer.render(url, null, LINKS_PER_PAGE)
        return html?.let { read(Jsoup.parse(it, url)) }.orEmpty()
    }
    // <-- KANSHO

    // KANSHO -->
    private suspend fun listingPage(key: String, page: Int, firstUrl: String, filterQuery: String? = null, kind: ShowKind? = null, loaded: org.jsoup.nodes.Document? = null): AnimesPage {
        // What the user searched for isn't kept.
        if (filterQuery != null || key.startsWith("search:")) return siteListingPage(key, page, firstUrl, filterQuery, kind, loaded)
        // Yesterday's "latest" is wrong rather than old.
        val latest = key == "latest"
        return remembered(key, page, if (latest) LATEST_MS else FRESH_MS, stale = !latest) { siteListingPage(key, page, firstUrl, kind = kind) }
            ?: AnimesPage(emptyList(), false)
    }
    // <-- KANSHO

    private suspend fun siteListingPage(key: String, page: Int, firstUrl: String, filterQuery: String? = null, kind: ShowKind? = null, loaded: org.jsoup.nodes.Document? = null): AnimesPage {
        val url = if (page <= 1) firstUrl else nextPages["$key#$page"] ?: return AnimesPage(emptyList(), false)
        val doc = loaded ?: loadRendered(url, config.taught?.show) // KANSHO
        val next = PageAnalyzer.nextPageUrl(doc) ?: ListPaging.nextUrl(doc, url, page) // KANSHO
        if (next != null && next != url) nextPages["$key#${page + 1}"] = next
        var cards = PageAnalyzer.parseListing(doc, config.listing ?: PageAnalyzer.detectListing(doc))
        // KANSHO: the site changed its layout since it was taught: find the list again rather than show nothing
        if (cards.isEmpty() && config.listing != null) cards = PageAnalyzer.parseListing(doc, PageAnalyzer.detectListing(doc))
        if (filterQuery != null) cards = cards.filter { it.title.contains(filterQuery, ignoreCase = true) }
        // KANSHO -->
        val any = cards.isNotEmpty()
        if (kind != null) cards = cards.filter { ShowKind.of(it.url) == kind }
        // An empty search is an answer; an empty list means something is wrong.
        if (cards.isEmpty() && page <= 1 && filterQuery == null && !key.startsWith("search:")) {
            throw WebSourceException(
                when {
                    any && kind != null -> SiteProblems.noKind(config.name, kind)
                    looksLikeShell(doc) -> SiteProblems.stayedEmpty(config.name)
                    else -> SiteProblems.noList(config.name)
                },
            )
        }
        // <-- KANSHO
        return AnimesPage(toAnimes(cards), next != null && next != url)
    }

    /** The cards without titles known to be in another language, when the user wants English only. */
    private suspend fun inLanguage(cards: List<Card>): List<Card> {
        val catalogue = fallback?.takeIf { it.available && it.englishOnly } ?: return cards
        val gate = Semaphore(6)
        return coroutineScope {
            cards.map { c ->
                async {
                    val english = gate.withPermit { suspendCatching { catalogue.isEnglish(TitleCleaner.clean(c.title, config.name), ShowKind.of(c.url)) }.getOrNull() }
                    c.takeIf { english != false }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private suspend fun toAnimes(all: List<Card>): List<SAnime> {
        val cards = inLanguage(all)
        // KANSHO -->
        // TMDB posters when there's a key: many sites' own images need the site's cookies or lazy-load, so they show blank.
        val fb = fallback?.takeIf { it.available }
        val posters: List<String?> = if (fb == null) {
            cards.map { null }
        } else {
            kotlinx.coroutines.coroutineScope {
                val gate = kotlinx.coroutines.sync.Semaphore(6)
                cards.map { c ->
                    async { gate.withPermit { runCatching { fb.poster(TitleCleaner.clean(c.title, config.name), ShowKind.of(c.url)) }.getOrNull() } }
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
    /**
     * What the site opens with: its shows and movies when it has lists of them, as the added page can be a page of
     * categories just as well. A site added by its TV or movie list opens with that one.
     */
    private suspend fun openingPage(page: Int): AnimesPage? {
        val l = lists()
        val added = config.listingUrl.trimEnd('/')
        return when (added) {
            l.tv?.trimEnd('/') -> kindPage(ShowKind.Tv, page)
            l.movie?.trimEnd('/') -> kindPage(ShowKind.Movie, page)
            else -> mixedPage(page)
        }?.takeIf { it.animes.isNotEmpty() || page > 1 }
    }

    override suspend fun getPopularAnime(page: Int): AnimesPage {
        val opening = suspendCatching { openingPage(page) }
        opening.getOrNull()?.let { return it }
        return suspendCatching { listingPage("popular", page, config.popularUrl ?: config.listingUrl) }
            // What kept the site's own lists from loading says more than what is wrong with the added page.
            .getOrElse { throw opening.exceptionOrNull() ?: it }
    }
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
        if (config.searchTemplate == null || PageAddress.isRoute(url) || (raw != null && looksLikeShell(raw))) {
            val cards = if (raw == null) emptyList() else searchCards(url, raw).filter { wanted == null || ShowKind.of(it.url).let { k -> k == null || k == wanted } }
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
            if (lists?.tv != null && lists?.movie != null) {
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
    private suspend fun fallbackPage(kind: FallbackKind, page: Int): AnimesPage =
        remembered("fallback:$kind", page) { findFallback(kind, page) } ?: AnimesPage(emptyList(), false)

    private suspend fun findFallback(kind: FallbackKind, page: Int): AnimesPage {
        val source = fallback?.takeIf { it.available } ?: return AnimesPage(emptyList(), false)
        val titles = source.titles(kind, page)
        val tpl = config.searchTemplate ?: return AnimesPage(emptyList(), false)
        val found = LinkedHashMap<String, SAnime>()
        val gate = kotlinx.coroutines.sync.Semaphore(3)
        val hits = coroutineScope {
            titles.take(FALLBACK_LOOKUPS).map { title ->
                async {
                    gate.withPermit {
                        val url = PageAnalyzer.fillTemplate(tpl, title).let { if (it.startsWith("http")) it else baseUrl + it }
                        val cards = suspendCatching { PageAnalyzer.parseListing(loadRendered(url, config.taught?.show), config.listing) }
                            .getOrDefault(emptyList())
                        FallbackMatcher.pick(title, cards)
                    }
                }
            }.awaitAll()
        }
        for (hit in hits) {
            hit?.let { c ->
                found.getOrPut(c.url) {
                    SAnime.create().apply {
                        this.url = c.url
                        this.title = TitleCleaner.clean(c.title, config.name)
                        thumbnail_url = c.thumbnail
                    }
                }
            }
        }
        return AnimesPage(found.values.toList(), titles.isNotEmpty())
    }
    // <-- KANSHO

    // KANSHO -->
    /** Searching the site for each word of a title, as extensions do, finds titles that share nothing but the word. */
    override val disableRelatedAnimesBySearch: Boolean get() = true

    /** What TMDB recommends for the title, as far as this site has it. */
    override suspend fun fetchRelatedAnimeList(anime: SAnime): List<SAnime> {
        val catalogue = fallback?.takeIf { it.available } ?: return emptyList()
        val l = lists()
        val parts = TitleAddress.parts(anime.url)
        val listed = ShowKind.entries.filter { parts != null && l.address(it)?.substringBefore("{id}") == parts.prefix }
        val kind = ShowKind.of(anime.url)?.takeIf { listed.isEmpty() || it in listed } ?: listed.singleOrNull()
        val similar = catalogue.similar(TitleCleaner.clean(anime.title, config.name), kind, parts?.id?.takeIf { listed.isNotEmpty() })
        val known = similar.mapNotNull { t -> l.address(t.kind)?.let { t.toAnime(it) } }
        return known.ifEmpty { onSite(similar.take(SIMILAR_LOOKUPS)) }.filter { it.url != anime.url }
    }

    /** The site's own pages for [titles], found by searching for each. */
    private suspend fun onSite(titles: List<CatalogTitle>): List<SAnime> {
        if (titles.isEmpty()) return emptyList()
        val template = findSearch() ?: return emptyList()
        // Leaves room for the page the user is looking at.
        val gate = Semaphore(2)
        return coroutineScope {
            titles.map { t ->
                async {
                    val url = PageAnalyzer.fillTemplate(template, t.title).let { if (it.startsWith("http")) it else baseUrl + it }
                    val cards = gate.withPermit { suspendCatching { searchCards(url) }.getOrDefault(emptyList()) }
                        .filter { c -> ShowKind.of(c.url).let { it == null || it == t.kind } }
                        .map { it.copy(title = TitleCleaner.clean(it.title, config.name)) }
                    FallbackMatcher.pick(t.title, cards)?.let { c ->
                        SAnime.create().apply {
                            this.url = c.url
                            title = t.title
                            thumbnail_url = t.poster ?: c.thumbnail
                        }
                    }
                }
            }.awaitAll().filterNotNull().distinctBy { it.url }
        }
    }
    // <-- KANSHO

    override suspend fun getAnimeDetails(anime: SAnime): SAnime {
        val doc = titlePage(anime.url) // KANSHO
        val meta = PageAnalyzer.pageMeta(doc)
        return anime.copy().apply {
            // KANSHO: single-page sites keep the site's own name/image on every page; keep the card's then
            val generic = isSiteName(meta.title) || !TitleCleaner.related(meta.title.orEmpty(), anime.title)
            // "Some Show (2008) Season 1 - Watch Free" says less than the card's "Some Show" did.
            val known = anime.title.isNotBlank() && meta.title?.startsWith(anime.title, ignoreCase = true) == true
            if (!generic && !known) meta.title?.let { title = TitleCleaner.clean(it, config.name).take(200) }
            if (generic) {
                // Only the window title says which title is open: it's right when the card had more text stuck to it.
                val page = TitleCleaner.clean(doc.title(), config.name)
                if (page.length > 2 && page != title && title.startsWith(page) && !isSiteName(page)) title = page
            }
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

    /** The same for a show's episodes, which sites often add by JavaScript to a page that otherwise came complete. */
    private suspend fun episodePage(url: String) = loadRendered(url, config.taught?.episode, TitleAddress.ownLinks(url)) { raw ->
        ShowKind.of(url) != ShowKind.Tv || PageAnalyzer.ownEpisodes(raw, url) != null || PageAnalyzer.detectEpisodes(raw).isNotEmpty()
    }

    /** Where the site plays an episode, once one of its episode buttons was tried. Empty when that led nowhere. */
    @Volatile private var episodeTemplate: String? = null

    /** Tries where sites usually play an episode. Only counts when the site also says that nonsense isn't there. */
    private suspend fun usualEpisode(url: String, id: Long): String? {
        if (PageAddress.isRoute(url) || episodeTemplate != null || usualTried) return null
        val own = TitleAddress.parts(url)?.prefix?.let { "$it{id}" }
        var offline = false
        val found = listOfNotNull(own, "$baseUrl/watch/tv/{id}", "$baseUrl/watch/{id}").firstOrNull { start ->
            suspend fun exists(rest: String) = try {
                request(start.replace("{id}", id.toString()) + rest)
                true
            } catch (_: IOException) {
                offline = true
                null
            } catch (_: WebSourceException) {
                false
            }
            exists("/1/1") == true && exists("/x9/x9") == false
        }
        usualTried = !offline
        return found?.let { "$it/{season}/{episode}" }
    }

    @Volatile private var usualTried = false

    private suspend fun episodeButton(url: String, id: Long, doc: org.jsoup.nodes.Document, episodes: List<CatalogEpisode>): String? {
        if (episodeTemplate != null) return null
        if (renderer == null || PageAnalyzer.detectEpisodes(doc, config.taught?.episode).isNotEmpty()) return null
        val led = suspendCatching { renderer.follow(url, EPISODE_LABEL) }.getOrNull()?.takeIf { PageAddress.sameSite(it, baseUrl) }
        return led?.let { PageAnalyzer.episodeTemplate(it, id) ?: PageAnalyzer.episodeTemplate(it, url, episodes) }
    }

    /** The show's number on TMDB, when the site's addresses hold it. */
    private suspend fun catalogueId(url: String): Long? {
        val prefix = lists().tvAddress?.substringBefore("{id}") ?: return null
        return TitleAddress.parts(url)?.takeIf { it.prefix == prefix }?.id
    }

    private fun fill(template: String, url: String, id: Long) = template.replace("{url}", url.trimEnd('/')).replace("{id}", id.toString())

    /** Every season without opening the page, once another show has taught where the site plays its episodes. */
    private suspend fun knownEpisodes(url: String): List<EpisodeLink>? {
        val template = episodeTemplate?.ifEmpty { null } ?: return null
        val catalogue = fallback?.takeIf { it.available } ?: return null
        val id = catalogueId(url) ?: return null
        val episodes = suspendCatching { catalogue.episodes(id) }.getOrNull().orEmpty().ifEmpty { return null }
        return episodeLinks(episodes, fill(template, url, id))
    }

    /** Every season of a title addressed by TMDB id; the page itself usually lists only the season that is open. */
    private suspend fun allEpisodes(url: String, title: String, doc: org.jsoup.nodes.Document): List<EpisodeLink>? {
        val catalogue = fallback?.takeIf { it.available } ?: return null
        val id = catalogueId(url) ?: return ownEpisodes(url, title, doc, catalogue)
        val episodes = suspendCatching { catalogue.episodes(id) }.getOrNull().orEmpty().ifEmpty { return null }
        val template = PageAnalyzer.episodeAddress(doc, id) ?: usualEpisode(url, id) ?: episodeButton(url, id, doc, episodes)
        if (template == null) {
            episodeTemplate = ""
            return null
        }
        // Only an address without this show's name in it fits the others.
        if (TitleAddress.slug(title).let { it.isEmpty() || it !in template }) episodeTemplate = template
        return episodeLinks(episodes, fill(template, url, id))
    }

    /** The same for a title with an address of the site's own: the page shows where its episodes are, the name which show it is. */
    private suspend fun ownEpisodes(url: String, title: String, doc: org.jsoup.nodes.Document, catalogue: ListFallback): List<EpisodeLink>? {
        val own = PageAnalyzer.ownEpisodes(doc, url) ?: return null
        // The window title of a page is often cleaner than the card was.
        val names = listOf(title, doc.title()).map { TitleCleaner.clean(it, config.name) }.filter { it.isNotBlank() }.distinct()
        val episodes = suspendCatching {
            names.firstNotNullOfOrNull { catalogue.idOf(it, ShowKind.Tv) }?.let { catalogue.episodes(it) }
        }.getOrNull().orEmpty()
        // Another show by the same name wouldn't have the episodes the page links to.
        val known = episodes.map { it.season to it.number }.toSet()
        if (episodes.isEmpty() || own.linked.count { it in known } * 10 < own.linked.size * 8) return null
        return episodeLinks(episodes, own.address)
    }

    private fun episodeLinks(episodes: List<CatalogEpisode>, address: String): List<EpisodeLink> {
        val several = episodes.map { it.season }.toSet().size > 1
        // Without TMDB's numbers an address made of them would lead nowhere.
        val listed = if ("{episodeId}" in address) episodes.filter { it.id != null && it.seasonId != null } else episodes
        return listed.map { e ->
            val plain = "Episode ${e.number}"
            EpisodeLink(
                url = address.replace("{season}", e.season.toString()).replace("{episode}", e.number.toString())
                    .replace("{seasonId}", e.seasonId.toString()).replace("{episodeId}", e.id.toString()),
                name = if (e.name.isNullOrBlank() || e.name.equals(plain, true)) plain else "$plain · ${e.name}",
                number = e.number.toFloat(),
                season = e.season.takeIf { several },
            )
        }.sortedWith(compareByDescending<EpisodeLink> { it.season ?: 0 }.thenByDescending { it.number })
    }
    // <-- KANSHO

    override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> {
        val known = knownEpisodes(anime.url) // KANSHO
        val doc = if (known.isNullOrEmpty()) episodePage(anime.url) else org.jsoup.nodes.Document(anime.url) // KANSHO
        val eps = known?.ifEmpty { null } ?: allEpisodes(anime.url, anime.title, doc) ?: PageAnalyzer.detectEpisodes(doc, config.taught?.episode) // KANSHO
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

    // KANSHO -->
    // Titles are saved with their whole address, which the default would put behind the site's once more.
    override fun getAnimeUrl(anime: SAnime): String = whole(anime.url)
    override fun getEpisodeUrl(episode: SEpisode): String = whole(episode.url)
    private fun whole(url: String) = if (url.startsWith("http")) url else baseUrl.trimEnd('/') + "/" + url.trimStart('/')
    // <-- KANSHO

    override suspend fun getSeasonList(anime: SAnime): List<SAnime> = emptyList()

    // KANSHO -->
    // The player asks for servers first. The default would request the episode behind the site's address once more.
    override suspend fun getHosterList(episode: SEpisode): List<Hoster> = getVideoList(episode).toHosterList()
    // <-- KANSHO

    override suspend fun getVideoList(episode: SEpisode): List<Video> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        // KANSHO
        val url = whole(episode.url)
        client.newCall(requestFor(url)).execute().use { resp ->
            val body = resp.body.string()
            if (PageAnalyzer.looksBlocked(resp.code, body)) {
                throw BrowserOnlyVideoException("${config.name} shows a bot check. Open it in the browser and pass it yourself.", url)
            }
            if (PageAnalyzer.looksDrmProtected(body)) {
                throw BrowserOnlyVideoException("This video is DRM-protected. Kanshō can't play it; use the site's own player in the browser.", url)
            }
            val doc = Jsoup.parse(body, resp.request.url.toString())
            val playHeaders = Headers.Builder().addAll(headers).add("Referer", url).build()
            val direct = PageAnalyzer.detectVideos(doc, body, config.taught?.video).filter { it.kind != VideoKind.EMBED }
            if (direct.isEmpty()) {
                throw BrowserOnlyVideoException("No directly playable video found on this page. Open it in the browser to watch it there.", url)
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
        private const val SIMILAR_LOOKUPS = 10 // KANSHO

        // KANSHO -->
        /** Raise when the list finder gets better, so saved sites are looked at again. */
        private const val KINDS_VERSION = 8
        private const val LINKS_PER_PAGE = 50
        private const val MAX_CANDIDATES = 3

        /** "3. The One Where…", "Episode 3" */
        private const val EPISODE_LABEL = """^(\d+\s*[.:]\s+\S|(episode|ep\.?)\s*\d+)"""

        /** Raise when lists are read differently, so saved ones are loaded again. */
        private const val LISTS_VERSION = 4
        private const val FRESH_MS = 15 * 60 * 1000L
        private const val LATEST_MS = 2 * 60 * 1000L
        private const val PAGE_MS = 60 * 1000L
        private const val MAX_PAGES = 6

        /** For lists that are shown from the last visit while they load again. */
        private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private const val MAX_SCROLL_PAGES = 8
        private val SEARCH_PATHS =
            listOf("/search?q={query}", "/search/{query}", "/?s={query}", "/search?query={query}", "/search?keyword={query}")
        // <-- KANSHO
    }
}

open class WebSourceException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The episode can only be watched on its own page, [url]. */
class BrowserOnlyVideoException(message: String, val url: String) : WebSourceException(message)
// <-- KANSHO

// KANSHO -->
/** TV show or movie, guessed from a card's address ("/movie/…", "/tv/…", "/series/…"). */
enum class ShowKind {
    Tv,
    Movie,
    ;

    companion object {
        private val movie = Regex("""(?i)/(movies?|films?|watch-movie|tmdb-movie)(/|-|$)|-movie(/|$)""")
        private val tv = Regex("""(?i)/(tv|tmdb-(?:tv|show|series)|tv-?shows?|tv-?series|series|shows?|seasons?|episodes?|drama|anime)(/|-|$)""")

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
