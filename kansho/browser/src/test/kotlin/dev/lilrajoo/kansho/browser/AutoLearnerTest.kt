package dev.lilrajoo.kansho.browser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// KANSHO -->
class AutoLearnerTest {
    private val host = "site.example"
    private val list = "https://site.example/"

    private fun click(sel: String, href: String, n: Int = 12) = LearnClick(sel, n, href, list)
    private fun showPage(url: String) = PageSignals(url, episodeLinks = 8, episodeSelector = "li.ep", episodeSelectorCount = 8)
    private fun episodePage(url: String) = PageSignals(url, hasPlayer = true, videoSelector = "div.player > iframe")

    @Test
    fun `one show is not enough`() {
        val l = AutoLearner()
        l.onClick(host, click("a.card", "https://site.example/show/a"), 0)
        assertNull(l.onPage(host, showPage("https://site.example/show/a"), 1000))
    }

    @Test
    fun `two different shows on a list of three or more learn the site`() {
        val l = AutoLearner()
        l.onClick(host, click("a.card", "https://site.example/show/a"), 0)
        l.onPage(host, showPage("https://site.example/show/a"), 1000)
        l.onClick(host, click("a.card", "https://site.example/show/b"), 5000)
        val got = l.onPage(host, showPage("https://site.example/show/b"), 6000)
        assertNotNull(got)
        assertEquals("a.card", got!!.show)
        assertEquals(list, got.listUrl)
        assertEquals("li.ep", got.episode)
    }

    @Test
    fun `two movies from a list learn the site`() {
        val l = AutoLearner()
        val movie = { u: String -> PageSignals(u) }
        l.onClick(host, click("a.card", "https://site.example/movie/a"), 0)
        assertNull(l.onPage(host, movie("https://site.example/movie/a"), 1000))
        l.onClick(host, click("a.card", "https://site.example/movie/b"), 5000)
        assertEquals("a.card", l.onPage(host, movie("https://site.example/movie/b"), 6000)?.show)
    }

    @Test
    fun `the same show twice does not count`() {
        val l = AutoLearner()
        repeat(2) {
            l.onClick(host, click("a.card", "https://site.example/show/a"), it * 5000L)
            assertNull(l.onPage(host, showPage("https://site.example/show/a/"), it * 5000L + 500))
        }
    }

    @Test
    fun `a selector matching fewer than three items is not a show list`() {
        val l = AutoLearner()
        listOf("a", "b").forEachIndexed { i, s ->
            l.onClick(host, click("a.x", "https://site.example/show/$s", n = 2), i * 5000L)
            assertNull(l.onPage(host, showPage("https://site.example/show/$s"), i * 5000L + 500))
        }
    }

    @Test
    fun `a click that led to a player is episode evidence and adds the video selector`() {
        val l = AutoLearner()
        l.onClick(host, click("a.card", "https://site.example/show/a"), 0)
        l.onPage(host, showPage("https://site.example/show/a"), 500)
        l.onClick(host, click("li.ep > a", "https://site.example/watch/1", n = 8), 3000)
        l.onPage(host, episodePage("https://site.example/watch/1"), 4000)
        l.onClick(host, click("a.card", "https://site.example/show/b"), 9000)
        val got = l.onPage(host, showPage("https://site.example/show/b"), 9500)!!
        assertEquals("li.ep > a", got.episode)
        assertEquals("div.player > iframe", got.video)
    }

    @Test
    fun `a stream seen later makes the click episode evidence`() {
        val l = AutoLearner()
        l.onClick(host, click("a.card", "https://site.example/show/a"), 0)
        l.onPage(host, showPage("https://site.example/show/a"), 500)
        l.onClick(host, click("a.card", "https://site.example/show/b"), 1000)
        l.onPage(host, showPage("https://site.example/show/b"), 1500)
        l.onClick(host, click("li.ep > a", "https://site.example/watch/9", n = 8), 3000)
        assertNull(l.onPage(host, PageSignals("https://site.example/watch/9"), 4000))
        val got = l.onMedia(host, "https://site.example/watch/9", 5000)
        assertEquals("li.ep > a", got?.episode)
    }

    @Test
    fun `a stale click is not matched to a page`() {
        val l = AutoLearner()
        l.onClick(host, click("a.card", "https://site.example/show/a"), 0)
        assertNull(l.onPage(host, showPage("https://site.example/show/a"), 60_000))
    }

    @Test
    fun `an ignored host never learns again`() {
        val l = AutoLearner()
        l.ignore(host)
        listOf("a", "b").forEachIndexed { i, s ->
            l.onClick(host, click("a.card", "https://site.example/show/$s"), i * 5000L)
            assertNull(l.onPage(host, showPage("https://site.example/show/$s"), i * 5000L + 500))
        }
    }

    @Test
    fun `learned picks are reported once until something new is known`() {
        val l = AutoLearner()
        listOf("a", "b").forEachIndexed { i, s ->
            l.onClick(host, click("a.card", "https://site.example/show/$s"), i * 5000L)
            l.onPage(host, showPage("https://site.example/show/$s"), i * 5000L + 500)
        }
        l.onClick(host, click("a.card", "https://site.example/show/c"), 20_000)
        assertNull(l.onPage(host, showPage("https://site.example/show/c"), 20_500))
    }
}
// <-- KANSHO
