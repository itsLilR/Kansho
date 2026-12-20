package dev.lilrajoo.kansho.websource

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.jsoup.Jsoup
import org.junit.jupiter.api.Test

// KANSHO -->
class SeasonAndMatchingTest {
    private fun doc(html: String) = Jsoup.parse(html, "https://example.com/show/x")

    @Test
    fun `single season site keeps working without season info`() {
        val eps = PageAnalyzer.detectEpisodes(
            doc("""<body><div>${(1..5).joinToString("") { """<a href="/w/x-episode-$it">Episode $it</a>""" }}</div></body>"""),
        )
        eps shouldHaveSize 5
        eps.first().number shouldBe 5f
        eps.all { it.season == null } shouldBe true
        PageAnalyzer.isMultiSeason(eps) shouldBe false
    }

    @Test
    fun `groups episodes under season headings`() {
        val html = """<body>
            <h3>Season 1</h3><ul>${(1..3).joinToString("") { """<li><a href="/w/a$it">Episode $it</a></li>""" }}</ul>
            <h3>Season 2</h3><ul>${(1..3).joinToString("") { """<li><a href="/w/b$it">Episode $it</a></li>""" }}</ul>
        </body>"""
        val eps = PageAnalyzer.detectEpisodes(doc(html))
        eps shouldHaveSize 6
        PageAnalyzer.isMultiSeason(eps) shouldBe true
        eps.first().season shouldBe 2
        eps.first().number shouldBe 3f
        eps.last().season shouldBe 1
    }

    @Test
    fun `groups episodes under season tabs`() {
        val html = """<body>
            <ul role="tablist"><li><a role="tab" href="#s1">Season 1</a></li><li><a role="tab" href="#s2">S02</a></li></ul>
            <div id="s1">${(1..2).joinToString("") { """<a href="/w/a$it">Ep $it</a>""" }}</div>
            <div id="s2">${(1..2).joinToString("") { """<a href="/w/b$it">Ep $it</a>""" }}</div>
        </body>"""
        val eps = PageAnalyzer.detectEpisodes(doc(html))
        eps shouldHaveSize 4
        eps.map { it.season }.toSet() shouldBe setOf(1, 2)
    }

    @Test
    fun `reads season from S01E02 labels`() {
        val html = """<body><a href="/w/1">S01E01 Pilot</a><a href="/w/2">S01E02 Two</a><a href="/w/3">S02E01 Back</a></body>"""
        val eps = PageAnalyzer.detectEpisodes(doc(html))
        eps shouldHaveSize 3
        eps.first().season shouldBe 2
    }

    @Test
    fun `season label parsing`() {
        PageAnalyzer.seasonOf("Season 2") shouldBe 2
        PageAnalyzer.seasonOf("S02") shouldBe 2
        PageAnalyzer.seasonOf("Series 3: Finale") shouldBe 3
        PageAnalyzer.seasonOf("Seasoned cooks") shouldBe null
        PageAnalyzer.seasonOf("Episode 4") shouldBe null
    }

    @Test
    fun `matches ep slugs and leading numbers`() {
        val html = """<body>
            <a href="/watch/show-ep-1/">Pilot</a><a href="/watch/show-ep-2/">Second</a><a href="/watch/show-ep-12/">Twelve</a>
        </body>"""
        PageAnalyzer.detectEpisodes(doc(html)).map { it.number } shouldBe listOf(12f, 2f, 1f)
        val html2 = """<body><a href="/p/aaa">1. Start</a><a href="/p/bbb">2. Middle</a><a href="/p/ccc">3. End</a></body>"""
        PageAnalyzer.detectEpisodes(doc(html2)).map { it.number } shouldBe listOf(3f, 2f, 1f)
    }

    @Test
    fun `numbered list of links uses position`() {
        val html = """<body><ol><li><a href="/p/aaa">The start</a></li><li><a href="/p/bbb">The middle</a></li><li><a href="/p/ccc">The end</a></li></ol></body>"""
        PageAnalyzer.detectEpisodes(doc(html)).map { it.number } shouldBe listOf(3f, 2f, 1f)
    }

    @Test
    fun `series url numbers are not mistaken for seasons`() {
        val html = """<body><a href="/series/12/ep-1">Episode 1</a><a href="/series/12/ep-2">Episode 2</a></body>"""
        PageAnalyzer.detectEpisodes(doc(html)).all { it.season == null } shouldBe true
    }

    @Test
    fun `taught episode selector wins`() {
        val html = """<body><div class="eps"><a href="/w/aaa">Alpha</a><a href="/w/bbb">Beta</a></div><a href="/other/ep-9">Episode 9</a></body>"""
        val eps = PageAnalyzer.detectEpisodes(doc(html), "div.eps > a")
        eps shouldHaveSize 2
        eps.map { it.name }.toSet() shouldBe setOf("Alpha", "Beta")
    }

    @Test
    fun `taught video selector finds the player source`() {
        val html = """<body><div id="player"><video><source src="/media/a.mp4"></video></div></body>"""
        val v = PageAnalyzer.detectVideos(doc(html), html, "#player")
        v.first().url shouldBe "https://example.com/media/a.mp4"
        val html2 = """<body><div class="box"><iframe src="https://embed.example.org/e/1"></iframe></div></body>"""
        PageAnalyzer.detectVideos(doc(html2), html2, "div.box").first().kind shouldBe VideoKind.EMBED
    }

    @Test
    fun `taught selectors survive serialization`() {
        val cfg = SiteConfig(1, "n", "https://e.com", listingUrl = "https://e.com", taught = TeachSelectors("a", "b", "c"))
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        json.decodeFromString<SiteConfig>(json.encodeToString(SiteConfig.serializer(), cfg)).taught shouldBe TeachSelectors("a", "b", "c")
    }
}
// <-- KANSHO

// KANSHO -->
class LiveViewTest {
    private fun cfg(listing: ListingSelectors? = null, taught: TeachSelectors? = null, live: Boolean? = null) =
        SiteConfig(1, "n", "https://e.com", listingUrl = "https://e.com", listing = listing, taught = taught, live = live)

    @Test
    fun `automatic mode goes live only when nothing was detected`() {
        cfg().useLive() shouldBe true
        cfg(listing = ListingSelectors("div.card")).useLive() shouldBe false
        cfg(taught = TeachSelectors(show = "div.card")).useLive() shouldBe false
    }

    @Test
    fun `explicit choice wins`() {
        cfg(listing = ListingSelectors("div.card"), live = true).useLive() shouldBe true
        cfg(live = false).useLive() shouldBe false
    }
}
// <-- KANSHO
