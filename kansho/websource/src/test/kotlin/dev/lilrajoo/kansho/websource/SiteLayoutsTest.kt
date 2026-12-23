package dev.lilrajoo.kansho.websource

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.network.NetworkHelper
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jsoup.Jsoup
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektScope
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.registry.default.DefaultRegistrar

/** Ways sites are built that used to leave the app with nothing. */
class SiteLayoutsTest {
    private val base = "https://shows.example"
    private val shell = "<html><head><title>Shows</title></head><body><div id=app></div></body></html>"

    @BeforeEach
    fun setup() {
        Injekt = InjektScope(DefaultRegistrar())
        Injekt.addSingleton<NetworkHelper>(mockk { every { defaultUserAgentProvider() } returns "test" })
    }

    private val client = OkHttpClient.Builder().addInterceptor(
        Interceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(shell.toResponseBody()).build()
        },
    ).build()

    private fun cards(prefix: String, n: Int = 10) = (1..n).joinToString("", "<div>", "</div>") {
        """<div class="card"><a href="$prefix$it"><img src="/$it.jpg" alt="Title $it"></a></div>"""
    }

    private class Site(val pages: Map<String, String>, val buttons: Map<String, String> = emptyMap()) : PageRenderer {
        override suspend fun render(url: String, waitFor: String?, links: Int) = pages[url]?.let { "<html><body>$it</body></html>" }
        override suspend fun follow(url: String, label: String) =
            buttons.entries.firstOrNull { Regex(label, RegexOption.IGNORE_CASE).containsMatchIn(it.key) }?.value
    }

    private suspend fun detect(site: Site, url: String = base) =
        SiteDetector({ FetchResult(200, shell, it) }, pauseMillis = 0, renderer = site).detect(url)

    @Test
    fun `a page built by JavaScript can be added`(): Unit = runBlocking {
        val out = detect(Site(mapOf(base to cards("/title/movie/some-"))))
        out.shouldBeInstanceOf<DetectionOutcome.Success>().config.listingUrl shouldBe base
        SiteDetector({ FetchResult(200, shell, it) }, pauseMillis = 0).detect(base).shouldBeInstanceOf<DetectionOutcome.Failed>()
    }

    @Test
    fun `pages behind a hash with a menu of buttons`(): Unit = runBlocking {
        val home = cards("#/movie/home-", 6)
        val site = Site(
            mapOf(
                base to home,
                "$base/#/series" to cards("#/tv/show-"),
                "$base/#/movies" to cards("#/movie/film-"),
                "$base/#/tv/show-1" to (1..3).joinToString("") { """<a href="#/watch/tv/show-1?season=1&episode=$it">Episode $it</a>""" },
                "$base/#/search?q=Title+1" to cards("#/movie/film-", 1),
                "$base/#/search?q=other" to cards("#/tv/other-", 2),
            ),
            mapOf("TV Shows" to "$base/#/series", "Movies" to "$base/#/movies"),
        )
        val config = detect(site).shouldBeInstanceOf<DetectionOutcome.Success>().config
        val source = WebSource(config, client, renderer = site)
        source.getPopularAnime(1).animes.take(4).map { it.url }.shouldContainExactly(
            "$base/#/tv/show-1",
            "$base/#/movie/film-1",
            "$base/#/tv/show-2",
            "$base/#/movie/film-2",
        )
        source.getEpisodeList(
            SAnime.create().apply {
                url = "$base/#/tv/show-1"
                title = "Title 1"
            },
        ).map { it.url }
            .shouldContainExactly((3 downTo 1).map { "$base/#/watch/tv/show-1?season=1&episode=$it" })
        source.getSearchAnime(1, "other", AnimeFilterList()).animes.size shouldBe 2
    }

    @Test
    fun `lists kept as one of many rows`() {
        val doc = Jsoup.parse("""<a href="/tv">TV</a><a href="/discover/more/genre/28/movie">Action</a><a href="/discover/more/popular/movie">More</a>""", base)
        val found = SectionFinder.kindCandidates(doc, base)
        found.tv.shouldContainExactly("$base/tv", "$base/discover/more/popular/tv")
        found.movie.shouldContainExactly("$base/discover/more/popular/movie")
    }

    @Test
    fun `a menu that comes after the titles is waited for`(): Unit = runBlocking {
        val sent = "<html><body>" + cards("/media/tmdb-movie-9") + "</body></html>"
        val plain = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body((if (chain.request().url.encodedPath == "/") sent else shell).toResponseBody()).build()
        }.build()
        val site = Site(
            mapOf(
                base to """<a href="/discover/more/popular/movie">More</a>""",
                "$base/discover/more/popular/movie" to cards("/media/tmdb-movie-1"),
                "$base/discover/more/popular/tv" to cards("/media/tmdb-tv-1"),
            ),
        )
        val config = SiteConfig(id = 1, name = "Shows", baseUrl = base, listingUrl = base, listing = ListingSelectors("div.card"))
        WebSource(config, plain, renderer = site).getPopularAnime(1).animes.take(2).map { it.url }
            .shouldContainExactly("$base/media/tmdb-tv-11", "$base/media/tmdb-movie-11")
    }

    @Test
    fun `a movie page may hold addresses that don't say what they are`() {
        val items = (1..12).joinToString("") {
            val k = if (it % 3 == 0) "title" else "movie"
            """<li><a href="#/$k/film-$it"><img src="/$it.jpg" alt="Film $it"></a></li>"""
        }
        KindPage.cards(Jsoup.parse("<ul>$items</ul>", "$base/#/movies"), null, ShowKind.Movie).size shouldBe 12
        KindPage.cards(Jsoup.parse("<ul>$items</ul>", "$base/#/series"), null, ShowKind.Tv).size shouldBe 0
    }

    @Test
    fun `a card's title comes without what is written around it`() {
        val card = """<li><a href="#/movie/avengers-doomsday-Wvr8M"><img src="/1.jpg" alt=""><span>Avengers: Doomsday</span><i>Movie</i><i>Sci-Fi</i><b>72%</b></a></li>"""
        PageAnalyzer.cardOf(Jsoup.parse(card, base).selectFirst("li")!!)?.title shouldBe "Avengers: Doomsday"
    }

    @Test
    fun `English only leaves out what is known to be in another language`(): Unit = runBlocking {
        var only = true
        val catalogue = object : ListFallback {
            override val available = true
            override val englishOnly get() = only
            override suspend fun titles(kind: FallbackKind, page: Int) = emptyList<String>()
            override suspend fun isEnglish(title: String, kind: ShowKind?) = when (title) {
                "Title 1" -> true
                "Title 2" -> false
                else -> null
            }
        }
        val site = Site(mapOf(base to cards("/show/some-", 8)))
        val config = SiteConfig(id = 1, name = "Shows", baseUrl = base, listingUrl = base, kindsVersion = 99)
        suspend fun titles() = WebSource(config, client, fallback = catalogue, renderer = site).getPopularAnime(1).animes.map { it.title }
        titles().shouldContainExactly((1..8).filter { it != 2 }.map { "Title $it" })
        only = false
        titles().size shouldBe 8
    }

    /** Knows one show and what goes with it. */
    private val catalogue = object : ListFallback {
        override val available = true
        override suspend fun titles(kind: FallbackKind, page: Int) = emptyList<String>()
        override suspend fun idOf(title: String, kind: ShowKind) = if (title == "Some Show") 1399L else null
        override suspend fun episodes(id: Long) = (1..2).flatMap { s -> (1..3).map { CatalogEpisode(s, it, null) } }
        override suspend fun similar(title: String, kind: ShowKind?, id: Long?) =
            listOf("Good Match", "Not Here").map { CatalogTitle(7, ShowKind.Tv, it, null, null) }
    }

    @Test
    fun `every season when the page links to the open one only`(): Unit = runBlocking {
        val site = Site(
            mapOf(
                "$base/#/tv/some-show-aB3" to "<a href='#/watch/tv/some-show-aB3?season=1&episode=1'>Pilot</a>",
                "$base/#/title/s1399" to "<a href='#/watch/s1399/1/1'>Pilot</a><a href='#/watch/s1399/1/2'>Two</a>",
                "$base/#/title/s1400" to "<a href='#/watch/s1400/9/1'>Episode 1</a><a href='#/watch/s1400/9/2'>Episode 2</a>",
            ),
        )
        val source = WebSource(SiteConfig(id = 1, name = "Shows", baseUrl = base, listingUrl = base, kindsVersion = 99), client, catalogue, site)
        suspend fun episodes(path: String) = source.getEpisodeList(
            SAnime.create().apply {
                url = base + path
                title = "Some Show"
            },
        ).map { it.url }
        episodes("/#/tv/some-show-aB3").let {
            it.size shouldBe 6
            it.first() shouldBe "$base/#/watch/tv/some-show-aB3?season=2&episode=3"
        }
        episodes("/#/title/s1399").let {
            it.size shouldBe 6
            it.first() shouldBe "$base/#/watch/s1399/2/3"
        }
        episodes("/#/title/s1400").size shouldBe 2
    }

    @Test
    fun `suggestions are what the catalogue recommends and the site has`(): Unit = runBlocking {
        val site = Site(
            mapOf(
                "$base/search?q=Good+Match" to """<a href="/tv/good-match"><img src="/1.jpg" alt="Good Match"></a><a href="/tv/match-game"><img src="/2.jpg" alt="Match Game"></a>""",
                "$base/search?q=Not+Here" to cards("/tv/trending-"),
            ),
        )
        val config = SiteConfig(id = 1, name = "Shows", baseUrl = base, listingUrl = base, kindsVersion = 99, searchTemplate = "/search?q={query}")
        val source = WebSource(config, client, catalogue, site)
        source.disableRelatedAnimesBySearch shouldBe true
        source.fetchRelatedAnimeList(
            SAnime.create().apply {
                url = "$base/tv/some-show"
                title = "Some Show"
            },
        ).map { it.url }.shouldContainExactly("$base/tv/good-match")
    }

    @Test
    fun `search keeps titles whose address doesn't say what they are`() {
        val doc = Jsoup.parse(cards("#/title/s", 2) + cards("#/movie/film-", 2) + cards("#/person/", 2), "$base/#/search")
        KindPage.results(doc, null).size shouldBe 4
    }

    @Test
    fun `a title with labels stuck to it`() {
        fun title(card: String) = PageAnalyzer.cardOf(Jsoup.parse(card, base).selectFirst("li")!!)?.title
        title("<li><a href='#/title/s2734'><img src='/1.jpg' alt=''><span>Law and Order</span><span>TV Show</span><span>TV</span><i>Crime</i></a></li>") shouldBe "Law and Order"
        title("<li><a href='#/title/s2734' aria-label='Law and Order, TV Show · Crime'><img src='/1.jpg' alt=''><b>TV</b><b>Crime</b></a></li>") shouldBe "Law and Order"
        title("<li><a href='/x/9'>Dune <span>2021</span></a></li>") shouldBe "Dune"
        title("<li><a href='/x/9'><i>4K</i><b>Dune</b><small>2021</small></a></li>") shouldBe "Dune"
        title("<li><a href='/x/9' aria-label='Lost'><b>Lost</b><small>2004 · Series</small></a></li>") shouldBe "Lost"
        title("<li><a href='/x/9'><b>1917</b></a></li>") shouldBe "1917"
    }

    @Test
    fun `a front page isn't a search page`(): Unit = runBlocking {
        fun films(vararg names: String) = names.joinToString("", "<div>", "</div>") {
            """<div class="card"><a href="#/movie/${it.lowercase()}-x1"><img src="/$it.jpg" alt="$it"></a></div>"""
        }
        val home = films("Dune", "Heat", "Alien", "Jaws", "Rocky", "Tron")
        val site = Site(
            mapOf(
                base to home,
                "$base/#/movies" to home,
                "$base/#/search?q=Dune" to home,
                "$base/#/search/Dune" to films("Dune"),
                "$base/#/search/other" to cards("#/tv/other-", 2),
            ),
        )
        val config = SiteConfig(
            id = 1,
            name = "Shows",
            baseUrl = base,
            listingUrl = base,
            kindsVersion = 5,
            tvUrl = "$base/#/series",
            movieUrl = "$base/#/movies",
            searchTemplate = "$base/?q={query}",
        )
        WebSource(config, client, renderer = site).getSearchAnime(1, "other", AnimeFilterList()).animes.size shouldBe 2

        // A "not found" page with some of the front page's titles on it, saved as the search page by an older version.
        val lost = films("Dune", "Heat")
        val wrong = "$base/#/search?q="
        val moved = Site(
            site.pages + mapOf("${wrong}Dune" to lost, "${wrong}other" to lost, "${wrong}zqxjkvw" to lost),
        )
        WebSource(config.copy(kindsVersion = 7, searchTemplate = "$wrong{query}"), client, renderer = moved)
            .getSearchAnime(1, "other", AnimeFilterList()).animes.size shouldBe 2
        WebSource(config.copy(kindsVersion = 7, searchTemplate = "$wrong{query}"), client, renderer = moved)
            .getSearchAnime(1, "other", AnimeFilterList()).animes.none { it.title == "Dune" } shouldBe true
    }

    @Test
    fun `episodes the page doesn't link to are looked for at the usual address`(): Unit = runBlocking {
        val sent = "<html><body>" + (1..9).joinToString("") { "<a href='/page/$it'>Page $it</a>" } + "</body></html>"
        val plain = OkHttpClient.Builder().addInterceptor { chain ->
            val there = "x9" !in chain.request().url.encodedPath && "/watch/" !in chain.request().url.encodedPath
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (there) 200 else 404).message("OK")
                .body(sent.toResponseBody()).build()
        }.build()
        val config = SiteConfig(
            id = 1, name = "Shows", baseUrl = base, listingUrl = base, kindsVersion = 99,
            tvUrl = "$base/tv", movieUrl = "$base/movies", tvAddress = "$base/tv/{id}", movieAddress = "$base/movie/{id}",
        )
        val source = WebSource(config, plain, catalogue)
        val show = SAnime.create().apply {
            url = "$base/tv/1399"
            title = "Some Show"
        }
        source.getEpisodeList(show).let {
            it.size shouldBe 6
            it.first().url shouldBe "$base/tv/1399/2/3"
        }
        source.getAnimeUrl(show) shouldBe "$base/tv/1399"
    }

    @Test
    fun `a site without list pages is known by its front page`(): Unit = runBlocking {
        val known = object : ListFallback {
            override val available = true
            override suspend fun titles(kind: FallbackKind, page: Int) = emptyList<String>()
            override suspend fun namesOf(id: Long, kind: ShowKind) = listOf("Title $id")
            override suspend fun find(query: String) = listOf(CatalogTitle(77, ShowKind.Movie, "Found", null, null))
        }
        val site = Site(mapOf(base to cards("/tv/", 3) + cards("/movie/", 5)))
        val source = WebSource(SiteConfig(id = 1, name = "Shows", baseUrl = base, listingUrl = base), client, known, site)
        source.getSearchAnime(1, "found", AnimeFilterList()).animes.map { it.url }.shouldContainExactly("$base/movie/77")
    }

    @Test
    fun `titles in a banner on every page aren't search results`(): Unit = runBlocking {
        val banner = """<div><a href="#/movie/title-1-x"><img src="/1.jpg" alt="Title 1"></a><a href="#/tv/late-x"><img src="/2.jpg" alt="Late"></a></div>"""
        fun page(vararg names: String) = banner + names.joinToString("", "<main><a href='#/home'>Home</a>", "</main>") {
            """<a href="#/movie/${it.lowercase().replace(' ', '-')}-x"><img src="/$it.jpg" alt="$it"></a>"""
        }
        val site = Site(
            mapOf(
                "$base/#/movies" to page("Title 1", "Heat", "Alien", "Jaws", "Rocky"),
                "$base/#/search?q=Title+1" to page("Title 1"),
                "$base/#/search?q=zqxjkvw" to page(),
                "$base/#/search?q=jaws" to page("Jaws"),
            ),
        )
        val config = SiteConfig(id = 1, name = "Shows", baseUrl = base, listingUrl = base, kindsVersion = 99, tvUrl = "$base/#/series", movieUrl = "$base/#/movies")
        WebSource(config, client, renderer = site).getSearchAnime(1, "jaws", AnimeFilterList()).animes.map { it.title }.shouldContainExactly("Jaws")
    }

    private val byId = object : ListFallback {
        override val available = true
        override suspend fun titles(kind: FallbackKind, page: Int) = emptyList<String>()
        override suspend fun episodes(id: Long) = (1..2).flatMap { s -> (1..3).map { CatalogEpisode(s, it, null, id * 10 + s, id * 100 + s * 10 + it) } }
    }

    private suspend fun episodes(source: WebSource, address: String) = source.getEpisodeList(
        SAnime.create().apply {
            url = address
            title = "Some Show"
        },
    ).map { it.url }

    private fun tmdbConfig(prefix: String) = SiteConfig(
        id = 1, name = "Shows", baseUrl = base, listingUrl = base, kindsVersion = 99,
        tvUrl = "$base/tv", movieUrl = "$base/movies", tvAddress = "$base$prefix{id}", movieAddress = "$base/movie/{id}",
    )

    @Test
    fun `the first show teaches where the others play`(): Unit = runBlocking {
        val site = Site(mapOf("$base/tv/1399" to "<a href='/watch/tv/1399?season=1&episode=1'>Pilot</a>"))
        val source = WebSource(tmdbConfig("/tv/"), client, byId, site)
        episodes(source, "$base/tv/1399").let {
            it.size shouldBe 6
            it.first() shouldBe "$base/watch/tv/1399?season=2&episode=3"
        }
        // Not one of the pages the site has here: it isn't opened.
        episodes(source, "$base/tv/77").first() shouldBe "$base/watch/tv/77?season=2&episode=3"
    }

    @Test
    fun `episodes added later to a page that came with its menu`(): Unit = runBlocking {
        val menu = (1..12).joinToString("", "<html><body>", "</body></html>") { "<a href='/genre/$it'>Genre $it</a>" }
        val sent = OkHttpClient.Builder().addInterceptor(
            Interceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(menu.toResponseBody()).build()
            },
        ).build()
        val site = Site(mapOf("$base/tv/1399" to (1..3).joinToString("") { "<a href='/watch/tv/1399?season=1&episode=$it'><b>E$it</b><i>49 min</i><p>Name $it</p></a>" }))
        // Without TMDB there is the season the page shows, with it all of them.
        episodes(WebSource(tmdbConfig("/tv/"), sent, null, site), "$base/tv/1399") shouldBe (3 downTo 1).map { "$base/watch/tv/1399?season=1&episode=$it" }
        episodes(WebSource(tmdbConfig("/tv/"), sent, byId, site), "$base/tv/1399").size shouldBe 6
    }

    @Test
    fun `episode addresses made of TMDB's own numbers`(): Unit = runBlocking {
        val site = object : PageRenderer {
            override suspend fun render(url: String, waitFor: String?, links: Int): String? = "<html><body><a href='/'>Home</a></body></html>"
            override suspend fun follow(url: String, label: String) = "$url/13991/139911"
        }
        val source = WebSource(tmdbConfig("/media/tmdb-tv-"), client, byId, site)
        episodes(source, "$base/media/tmdb-tv-1399-some-show").first() shouldBe "$base/media/tmdb-tv-1399-some-show/13992/139923"
        episodes(source, "$base/media/tmdb-tv-77").first() shouldBe "$base/media/tmdb-tv-77/772/7723"
        PageAnalyzer.episodeTemplate("$base/media/tmdb-tv-1399/5/6", "$base/media/tmdb-tv-1399", byId.episodes(1399)) shouldBe null
    }

    @Test
    fun `an episode's length isn't part of its number`() {
        val list = (1..3).joinToString("") {
            "<a href='/watch/a-show?season=1&episode=$it'><span>Episode $it</span><span>30m</span><span>21 Aug 2009</span><b>Guest $it</b></a>"
        }
        PageAnalyzer.detectEpisodes(Jsoup.parse(list, "$base/tv/a-show")).map { it.number to it.name } shouldBe
            (3 downTo 1).map { it.toFloat() to "Episode $it · Guest $it" }
    }

    @Test
    fun `a site's slogan isn't a title`() {
        TitleCleaner.related("Movies, TV shows and anime", "Eshref Tek") shouldBe false
        TitleCleaner.related("Eshref Tek (2026)", "Eshref Tek") shouldBe true
        TitleCleaner.related("進撃の巨人", "Attack on Titan") shouldBe false
    }

    @Test
    fun `reads where an episode button led`() {
        PageAnalyzer.episodeTemplate("$base/watch/33238/1/1", 33238) shouldBe "$base/watch/{id}/{season}/{episode}"
        PageAnalyzer.episodeTemplate("$base/watch/99/1/1", 33238) shouldBe null
    }

    @Test
    fun `a place on the page isn't another page`() {
        PageAddress.page("$base/list#top") shouldBe "$base/list"
        PageAddress.page("$base/#/tv/a") shouldBe "$base/#/tv/a"
        PageAddress.isRoute("#/") shouldBe false
        PageAddress.sameSite("https://www.shows.example/a", base) shouldBe true
        PageAddress.sameSite("$base/search?q={query}", base) shouldBe true
        PageAddress.sameSite("https://ads.example/a", base) shouldBe false
    }
}
