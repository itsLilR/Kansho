package dev.lilrajoo.kansho.websource

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.jsoup.Jsoup
import org.junit.jupiter.api.Test

// KANSHO -->
class SectionFinderTest {
    private fun find(html: String) = SectionFinder.find(Jsoup.parse(html, "https://demo.example/"), "https://demo.example")

    @Test fun `finds sections from nav links by url`() {
        val s = find(
            """<nav><a href="/popular">Popular</a><a href="/latest-releases">New</a><a href="/trending">Hot</a>
            <a href="https://other.example/popular">Elsewhere</a></nav>""",
        )
        s.popular shouldBe "https://demo.example/popular"
        s.latest shouldBe "https://demo.example/latest-releases"
        s.trending shouldBe "https://demo.example/trending"
    }

    @Test fun `finds sections by link text and sort parameters`() {
        val s = find(
            """<a href="/browse?sort=views">Browse</a><a href="/list/new">Recently Added</a><a href="/x/3">Most Watched</a>""",
        )
        s.popular shouldBe "https://demo.example/browse?sort=views"
        s.latest shouldBe "https://demo.example/list/new"
    }

    @Test fun `no sections when the nav has none`() {
        find("""<a href="/about">About</a><a href="/show/1">Hot Fuzz</a>""").let {
            it.popular shouldBe null
            it.latest shouldBe null
        }
    }

    @Test fun `prefers the shortest section page over deep links`() {
        find("""<a href="/popular/2024/all-the-best">Popular picks</a><a href="/popular">Popular</a>""")
            .popular shouldBe "https://demo.example/popular"
    }

    @Test fun `fallback matching needs an exact title`() {
        val cards = listOf(Card("/a", "Dune: Part Two", null), Card("/b", "Dune", null))
        FallbackMatcher.pick("Dune", cards)?.url shouldBe "/b"
        FallbackMatcher.pick("Dune Messiah", cards) shouldBe null
    }

    private val card = { i: Int -> """<div class="card"><a href="/show/$i"><img src="/p$i.jpg"></a><h3>Show $i</h3></div>""" }
    private fun page(ids: IntRange, nav: String = "") =
        """<html><body>$nav<form action="/search"><input type="search" name="q"></form>
        <div id="list">${ids.joinToString("") { card(it) }}</div></body></html>"""

    @Test fun `detection keeps only section pages that really list shows`(): Unit = runBlocking {
        val nav = """<a href="/popular">Popular</a><a href="/latest">Latest</a><a href="/trending">Trending</a>"""
        val pages = mapOf(
            "https://demo.example/" to page(1..5, nav),
            "https://demo.example/popular" to page(6..10),
            "https://demo.example/latest" to "<html><body><p>Coming soon</p></body></html>",
            "https://demo.example/trending" to page(1..5), // same as the front page: not a real section
            "https://demo.example/show/1" to "<html><body>x</body></html>",
        )
        val out = SiteDetector({ u -> (pages[u] ?: pages["$u/"])?.let { FetchResult(200, it, u) } ?: FetchResult(404, "", u) }, 0)
            .detect("demo.example") as DetectionOutcome.Success
        out.config.popularUrl shouldBe "https://demo.example/popular"
        out.config.latestUrl shouldBe null
        out.config.trendingUrl shouldBe null
    }
}
// <-- KANSHO
