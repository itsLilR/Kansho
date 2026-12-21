package dev.lilrajoo.kansho.websource

import io.kotest.matchers.shouldBe
import org.jsoup.Jsoup
import org.junit.jupiter.api.Test

// KANSHO -->
class KindListsTest {
    private fun kinds(html: String) = SectionFinder.findKinds(Jsoup.parse(html, "https://demo.example/"), "https://demo.example")

    @Test fun `finds tv and movie lists from nav paths`() {
        val k = kinds("""<nav><a href="/tv-shows">TV Shows</a><a href="/movies">Movies</a><a href="/movie/5-x">One</a></nav>""")
        k.tv shouldBe "https://demo.example/tv-shows"
        k.movie shouldBe "https://demo.example/movies"
    }

    @Test fun `finds lists by link text when paths are unusual`() {
        val k = kinds("""<a href="/browse/s">Series</a><a href="/browse/m">Films</a>""")
        k.tv shouldBe "https://demo.example/browse/s"
        k.movie shouldBe "https://demo.example/browse/m"
    }

    @Test fun `ignores single titles and other hosts`() {
        val k = kinds("""<a href="/tv/12-some-show">Some show</a><a href="https://other.example/movies">Movies</a>""")
        k.tv shouldBe null
        k.movie shouldBe null
    }

    @Test fun `old saved config without the new fields still decodes as unchecked`() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val c = json.decodeFromString<SiteConfig>("""{"id":1,"name":"a","baseUrl":"https://a.example","listingUrl":"https://a.example/"}""")
        c.kindsChecked shouldBe false
        c.tvUrl shouldBe null
    }

    @Test fun `pages are found from numbered links`() {
        val doc = Jsoup.parse("""<a href="/tv?page=1">1</a><a href="/tv?page=2">2</a><a href="/tv?page=3">3</a>""", "https://demo.example/tv")
        ListPaging.nextUrl(doc, "https://demo.example/tv", 1) shouldBe "https://demo.example/tv?page=2"
        val p2 = Jsoup.parse("""<a href="/tv/page/3">3</a><a href="/tv/page/4">4</a>""", "https://demo.example/tv/page/2")
        ListPaging.nextUrl(p2, "https://demo.example/tv/page/2", 2) shouldBe "https://demo.example/tv/page/3"
    }

    @Test fun `page number patterns are read and replaced`() {
        ListPaging.pageOf("https://x.example/a?page=4") shouldBe 4
        ListPaging.withPage("https://x.example/a/page/4", 9) shouldBe "https://x.example/a/page/9"
        ListPaging.pageOf("https://x.example/a") shouldBe null
    }
}
// <-- KANSHO
