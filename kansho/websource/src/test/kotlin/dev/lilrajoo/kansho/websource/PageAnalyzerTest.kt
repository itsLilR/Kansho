package dev.lilrajoo.kansho.websource

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.jsoup.Jsoup
import org.junit.jupiter.api.Test

// KANSHO -->
class PageAnalyzerTest {

    private fun doc(html: String, url: String = "https://example.com/") = Jsoup.parse(html, url)

    private val homeHtml = """
        <html><head><title>Home | ExampleTV</title>
        <meta property="og:site_name" content="ExampleTV">
        <link rel="icon" href="/fav.png">
        <script type="application/ld+json">
        {"@context":"https://schema.org","@type":"WebSite","name":"ExampleTV","url":"https://example.com/",
         "potentialAction":{"@type":"SearchAction","target":{"@type":"EntryPoint","urlTemplate":"https://example.com/search?q={search_term_string}"},"query-input":"required name=search_term_string"}}
        </script></head><body>
        <nav><ul><li><a href="/a">A</a></li><li><a href="/b">B</a></li><li><a href="/c">C</a></li><li><a href="/d">D</a></li><li><a href="/e">E</a></li></ul></nav>
        <div id="grid">
          ${(1..6).joinToString("") { """<div class="card"><a href="/show/$it"><img src="/p$it.jpg" alt="Show $it"></a><h3 class="title">Show $it</h3></div>""" }}
        </div>
        <a rel="next" href="/page/2">Next</a>
        </body></html>
    """.trimIndent()

    @Test
    fun `site identity from open graph and favicon`() {
        val d = doc(homeHtml)
        PageAnalyzer.siteName(d, "example.com") shouldBe "ExampleTV"
        PageAnalyzer.iconUrl(d) shouldBe "https://example.com/fav.png"
    }

    @Test
    fun `search template from JSON-LD SearchAction`() {
        PageAnalyzer.searchTemplate(doc(homeHtml)) shouldBe "https://example.com/search?q={query}"
    }

    @Test
    fun `search template from GET form with hidden inputs`() {
        val d = doc("""<form action="/find" method="get"><input type="hidden" name="type" value="tv"><input type="text" name="keyword"></form>""")
        PageAnalyzer.searchTemplate(d) shouldBe "https://example.com/find?keyword={query}&type=tv"
    }

    @Test
    fun `post forms are not search forms`() {
        PageAnalyzer.searchTemplate(doc("""<form method="post" action="/login"><input type="text" name="q"></form>""")).shouldBeNull()
    }

    @Test
    fun `open search description`() {
        val xml = """<OpenSearchDescription><Url type="application/rss+xml" template="https://e.com/rss?q={searchTerms}"/><Url type="text/html" template="https://e.com/s?q={searchTerms}&amp;p={startPage?}"/></OpenSearchDescription>"""
        PageAnalyzer.openSearchTemplate(xml) shouldBe "https://e.com/s?q={query}&p=1"
    }

    @Test
    fun `fill template encodes the query`() {
        PageAnalyzer.fillTemplate("https://e.com/s?q={query}", "one punch & man") shouldBe "https://e.com/s?q=one+punch+%26+man"
    }

    @Test
    fun `repeated card structure is detected and nav is ignored`() {
        val d = doc(homeHtml)
        val sel = PageAnalyzer.detectListing(d)
        sel.shouldNotBeNull()
        val cards = PageAnalyzer.parseListing(d, sel)
        cards shouldHaveSize 6
        cards[0].title shouldBe "Show 1"
        cards[0].url shouldBe "https://example.com/show/1"
        cards[0].thumbnail shouldBe "https://example.com/p1.jpg"
    }

    @Test
    fun `no listing on a page without repeated items`() {
        PageAnalyzer.detectListing(doc("<body><p>hello</p><a href='/x'>x</a></body>")).shouldBeNull()
    }

    @Test
    fun `JSON-LD ItemList is used for listings`() {
        val d = doc(
            """<script type="application/ld+json">{"@type":"ItemList","itemListElement":[
            {"@type":"ListItem","item":{"url":"/m/1","name":"One","image":"/1.jpg"}},{"@type":"ListItem","item":{"url":"/m/2","name":"Two"}}]}</script>""",
        )
        val cards = PageAnalyzer.parseListing(d, null)
        cards shouldHaveSize 2
        cards[1].url shouldBe "https://example.com/m/2"
    }

    @Test
    fun `next page link`() {
        PageAnalyzer.nextPageUrl(doc(homeHtml)) shouldBe "https://example.com/page/2"
    }

    @Test
    fun `episodes are found, deduplicated and newest first`() {
        val d = doc(
            """<body><nav><a href="/episode-99">Episode 99</a></nav><ul>
            <li><a href="/watch/show-episode-1">Episode 1</a></li><li><a href="/watch/show-episode-2">Episode 2</a></li>
            <li><a href="/watch/show-episode-3">Ep 3</a></li><li><a href="/watch/show-episode-3b">Episode 3</a></li></ul></body>""",
        )
        val eps = PageAnalyzer.detectEpisodes(d)
        eps.map { it.number } shouldBe listOf(3f, 2f, 1f)
        eps.last().url shouldBe "https://example.com/watch/show-episode-1"
    }

    @Test
    fun `a single numbered link is not an episode list`() {
        PageAnalyzer.detectEpisodes(doc("""<a href="/page/2">2</a>""")) shouldHaveSize 0
    }

    @Test
    fun `episode numbers from season-episode text`() {
        val d = doc("""<a href="/a">S01E04 The Name</a><a href="/b">S01E05 Another</a>""")
        PageAnalyzer.detectEpisodes(d).map { it.number } shouldBe listOf(5f, 4f)
    }

    @Test
    fun `metadata from JSON-LD movie`() {
        val d = doc(
            """<script type="application/ld+json">{"@type":"Movie","name":"Big Film","description":"Plot.","image":"/b.jpg","genre":["Drama","Sci-Fi"]}</script>""",
        )
        val m = PageAnalyzer.pageMeta(d)
        m.title shouldBe "Big Film"
        m.genres shouldBe listOf("Drama", "Sci-Fi")
        m.image shouldBe "https://example.com/b.jpg"
        m.type shouldBe "Movie"
        PageAnalyzer.classify(d) shouldBe PageKind.MOVIE_OR_EPISODE
    }

    @Test
    fun `metadata falls back to Open Graph`() {
        val d = doc("""<head><meta property="og:title" content="OG Title"><meta property="og:description" content="D"><meta property="og:image" content="https://x/y.jpg"></head>""")
        PageAnalyzer.pageMeta(d).title shouldBe "OG Title"
    }

    @Test
    fun `videos from video element, og and scripts, embeds last`() {
        val d = doc(
            """<head><meta property="og:video" content="https://cdn.e.com/a.mp4"></head><body>
            <iframe src="https://player.other.com/embed/1"></iframe>
            <video><source src="/v/720.mp4" label="720p"></video>
            <script>var s = {"file":"https:\/\/cdn.e.com\/master.m3u8?t=1"};</script></body>""",
        )
        val v = PageAnalyzer.detectVideos(d)
        v.map { it.kind } shouldBe listOf(VideoKind.DIRECT, VideoKind.DIRECT, VideoKind.HLS, VideoKind.EMBED)
        v.first { it.kind == VideoKind.HLS }.url shouldBe "https://cdn.e.com/master.m3u8?t=1"
    }

    @Test
    fun `drm markers are recognised`() {
        PageAnalyzer.looksDrmProtected("<ContentProtection schemeIdUri='urn:uuid:edef8ba9'>") shouldBe true
        PageAnalyzer.looksDrmProtected("<video src=a.mp4>") shouldBe false
    }

    @Test
    fun `cloudflare challenge is detected, normal pages are not`() {
        PageAnalyzer.looksBlocked(403, "<title>Just a moment...</title>") shouldBe true
        PageAnalyzer.looksBlocked(503, "<div id=cf-chl-widget>") shouldBe true
        PageAnalyzer.looksBlocked(200, homeHtml) shouldBe false
    }

    @Test
    fun `series page is classified`() {
        val d = doc("""<a href="/e/episode-1">Episode 1</a><a href="/e/episode-2">Episode 2</a>""")
        PageAnalyzer.classify(d) shouldBe PageKind.SERIES
    }
}
// <-- KANSHO
