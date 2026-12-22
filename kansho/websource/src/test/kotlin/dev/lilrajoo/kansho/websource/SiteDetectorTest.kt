package dev.lilrajoo.kansho.websource

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

// KANSHO -->
class SiteDetectorTest {

    private val card = { i: Int -> """<div class="card"><a href="/show/$i"><img src="/p$i.jpg"></a><h3>Show $i</h3></div>""" }
    private val home = """<html><head><meta property="og:site_name" content="DemoTV"></head><body>
        <form action="/search" method="get"><input type="search" name="q"></form>
        <div id="list">${(1..5).joinToString("") { card(it) }}</div></body></html>"""
    private val title = """<html><head><script type="application/ld+json">{"@type":"TVSeries","name":"Show 1"}</script></head>
        <body><a href="/ep/1">Episode 1</a><a href="/ep/2">Episode 2</a></body></html>"""

    private fun detector(pages: Map<String, FetchResult>) =
        SiteDetector({ url -> pages[url] ?: pages["$url/"] ?: FetchResult(404, "", url) }, pauseMillis = 0)

    @Test
    fun `detects a simple site and saves a config`(): Unit = runBlocking {
        val out = detector(
            mapOf(
                "https://demo.example/" to FetchResult(200, home, "https://demo.example/"),
                "https://demo.example/show/1" to FetchResult(200, title, "https://demo.example/show/1"),
            ),
        ).detect("demo.example")
        out.shouldBeInstanceOf<DetectionOutcome.Success>()
        out.config.name shouldBe "DemoTV"
        out.config.searchTemplate shouldBe "https://demo.example/search?q={query}"
        out.config.report.steps.first { it.name == "Episodes" }.ok shouldBe true
    }

    @Test
    fun `bot check is reported as blocked, not bypassed`(): Unit = runBlocking {
        val out = detector(
            mapOf("https://demo.example/" to FetchResult(403, "<title>Just a moment...</title>", "https://demo.example/")),
        ).detect("https://demo.example")
        out.shouldBeInstanceOf<DetectionOutcome.Blocked>()
    }

    @Test
    fun `page without a list fails with a report`(): Unit = runBlocking {
        val out = detector(
            mapOf("https://demo.example/" to FetchResult(200, "<body><p>hi</p></body>", "https://demo.example/")),
        ).detect("https://demo.example")
        out.shouldBeInstanceOf<DetectionOutcome.Failed>()
    }

    @Test
    fun `bad input is rejected and ids are stable per host`() {
        SiteDetector.normaliseUrl("not a url") shouldBe null
        SiteDetector.normaliseUrl("localhost") shouldBe null
        SiteDetector.idFor("www.Demo.example") shouldBe SiteDetector.idFor("demo.example")
    }

    @Test
    fun `cancelling during a fetch stops detection instead of being swallowed`() {
        val ran = runCatching {
            runBlocking {
                SiteDetector({ throw kotlinx.coroutines.CancellationException("closed") }, pauseMillis = 0).detect("demo.example")
            }
        }
        ran.exceptionOrNull().shouldBeInstanceOf<kotlinx.coroutines.CancellationException>()
    }

    @Test
    fun `an unusable redirect address fails cleanly`(): Unit = runBlocking {
        val out = detector(
            mapOf("https://demo.example/" to FetchResult(200, home, "https://bad host/")),
        ).detect("demo.example")
        out.shouldBeInstanceOf<DetectionOutcome.Failed>()
    }
}
// <-- KANSHO
