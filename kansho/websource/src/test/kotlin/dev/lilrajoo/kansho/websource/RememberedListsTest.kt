package dev.lilrajoo.kansho.websource

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.network.NetworkHelper
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektScope
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.registry.default.DefaultRegistrar
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class RememberedListsTest {
    @TempDir
    lateinit var dir: File

    private val base = "https://shows.example"
    private val requests = CopyOnWriteArrayList<String>()
    private var version = "a"
    private var time = 1_000_000_000L

    @BeforeEach
    fun setup() {
        Injekt = InjektScope(DefaultRegistrar())
        Injekt.addSingleton<NetworkHelper>(mockk { every { defaultUserAgentProvider() } returns "test" })
    }

    private val client = OkHttpClient.Builder().addInterceptor(
        Interceptor { chain ->
            val url = chain.request().url
            requests += url.encodedPath + (url.query?.let { "?$it" } ?: "")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body(url.encodedPath, url.queryParameter("page")?.toInt() ?: 1).toResponseBody()).build()
        },
    ).build()

    private fun body(path: String, page: Int): String = when {
        path == "/" || path == "/shell" || path.startsWith("/movies") || path.startsWith("/tv") -> "<html><div id=app></div></html>"
        else -> cards("show-$version-$page", "tv") + """<a rel="next" href="$base/list?page=${page + 1}">Next</a>"""
    }

    private fun cards(name: String, kind: String) = (1..10).joinToString("", "<html><div>", "</div>") {
        """<div class="card"><a href="$base/$kind/$name-$it"><img src="/$it.jpg" alt="$name $it"></a></div>"""
    }

    private fun config(home: String = "$base/list") = SiteConfig(
        id = 1,
        name = "Shows",
        baseUrl = base,
        listingUrl = home,
        listing = ListingSelectors("div.card"),
        kindsVersion = 99,
    )

    private fun source(config: SiteConfig = config(), renderer: PageRenderer? = null) =
        WebSource(config, client, renderer = renderer, saved = ListCache(dir) { time })

    @Test
    fun `a list opened before needs no request, also after a restart`(): Unit = runBlocking {
        val first = source().getPopularAnime(1)
        requests.shouldContainExactly("/list")

        val again = source().getPopularAnime(1)
        requests.shouldContainExactly("/list")
        again.animes.map { it.url to it.title } shouldBe first.animes.map { it.url to it.title }
        again.hasNextPage shouldBe true
    }

    @Test
    fun `the page after a remembered one still loads`(): Unit = runBlocking {
        source().getPopularAnime(1)
        source().getPopularAnime(2).animes.isEmpty() shouldBe true // nothing known about page 2 on its own
        source().run {
            getPopularAnime(1)
            getPopularAnime(2).animes.first().url shouldBe "$base/tv/show-a-2-1"
        }
        requests.shouldContainExactly("/list", "/list?page=2")
    }

    @Test
    fun `an old list is shown at once and loaded again for the next visit`(): Unit = runBlocking {
        source().getPopularAnime(1)
        version = "b"
        time += 60 * 60 * 1000L

        source().getPopularAnime(1).animes.first().url shouldBe "$base/tv/show-a-1-1"
        withTimeout(5_000) {
            while (source().getPopularAnime(1).animes.first().url != "$base/tv/show-b-1-1") delay(20)
        }
    }

    @Test
    fun `a list from days ago isn't shown`(): Unit = runBlocking {
        source().getPopularAnime(1)
        version = "b"
        time += 3 * ListCache.KEEP_MS

        source().getPopularAnime(1).animes.first().url shouldBe "$base/tv/show-b-1-1"
    }

    @Test
    fun `old latest updates are loaded again first`(): Unit = runBlocking {
        val config = config().copy(latestUrl = "$base/latest")
        source(config).getLatestUpdates(1)
        version = "b"
        time += 10 * 60 * 1000L

        source(config).getLatestUpdates(1).animes.first().url shouldBe "$base/tv/show-b-1-1"
    }

    @Test
    fun `searches aren't saved`(): Unit = runBlocking {
        source(config().copy(searchTemplate = "$base/search?q={query}")).getSearchAnime(1, "show", AnimeFilterList())
        dir.listFiles().orEmpty().size shouldBe 0
    }

    @Test
    fun `details and episodes load the page once`(): Unit = runBlocking {
        val source = source()
        val anime = SAnime.create().apply {
            url = "$base/list"
            title = "Some show"
        }
        source.getAnimeDetails(anime)
        source.getEpisodeList(anime)
        requests.shouldContainExactly("/list")
    }

    @Test
    fun `a site with full lists opens with them instead of the page that was added`(): Unit = runBlocking {
        val catalog = mockk<ListFallback> {
            every { available } returns true
            every { englishOnly } returns false
            coEvery { catalog(any(), any(), any(), any()) } answers {
                val kind = firstArg<ShowKind>()
                CatalogPage(listOf(CatalogTitle(7, kind, "Some $kind", null, null)), true)
            }
        }
        val config = config().copy(tvUrl = "$base/tv", movieUrl = "$base/movies", tvAddress = "$base/tv/{id}", movieAddress = "$base/movie/{id}")
        fun popular(config: SiteConfig) = runBlocking {
            WebSource(config, client, fallback = catalog).getPopularAnime(1).animes.map { it.url }
        }
        popular(config).shouldContainExactly("$base/tv/7", "$base/movie/7")
        popular(config.copy(listingUrl = "$base/tv/")).shouldContainExactly("$base/tv/7")
    }

    @Test
    fun `a site added while a video was playing finds its lists on the front page`(): Unit = runBlocking {
        var known: SiteConfig? = null
        val renderer = object : PageRenderer {
            override suspend fun render(url: String, waitFor: String?, links: Int) = when {
                url == base -> """<a href="$base/tv">TV Shows</a><a href="$base/movies">Movies</a>"""
                url.endsWith("/tv") -> cards("one", "tv")
                url.endsWith("/movies") -> cards("two", "movie")
                else -> "<html><video></video></html>"
            }
        }
        val added = config(home = "$base/shell").copy(kindsVersion = 2, tvUrl = null, movieUrl = null)
        val source = WebSource(added, client, renderer = renderer, onConfigUpdated = { known = it }, saved = ListCache(dir) { time })
        source.getPopularAnime(1).animes.take(2).map { it.url }.shouldContainExactly("$base/tv/one-1", "$base/movie/two-1")

        // What was learned is saved, which makes a new source: it still has the lists.
        requests.clear()
        source(known!!.copy(kindsVersion = 99)).getPopularAnime(1).animes.first().url shouldBe "$base/tv/one-1"
        requests.size shouldBe 0
    }

    @Test
    fun `shows and movies of a JavaScript site are read side by side`(): Unit = runBlocking {
        // Each page is only done once the other one was asked for too.
        val asked = mapOf("$base/tv" to CompletableDeferred<Unit>(), "$base/movies" to CompletableDeferred())
        val renderer = object : PageRenderer {
            override suspend fun render(url: String, waitFor: String?, links: Int): String? {
                asked[url]?.complete(Unit)
                asked.values.forEach { it.await() }
                return if (url.endsWith("/tv")) cards("one", "tv") else cards("two", "movie")
            }
        }
        val page = withTimeout(5_000) { source(config(home = "$base/").copy(tvUrl = "$base/tv", movieUrl = "$base/movies"), renderer).getPopularAnime(1) }
        page.animes.take(2).map { it.url }.shouldContainExactly("$base/tv/one-1", "$base/movie/two-1")
    }
}
