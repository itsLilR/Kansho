package dev.lilrajoo.kansho.websource

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.interceptor.BotCheckException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektScope
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.registry.default.DefaultRegistrar
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class SiteProblemsTest {
    private val base = "https://shows.example"

    @BeforeEach
    fun setup() {
        Injekt = InjektScope(DefaultRegistrar())
        Injekt.addSingleton<NetworkHelper>(mockk { every { defaultUserAgentProvider() } returns "test" })
    }

    private fun source(answer: (String) -> Pair<Int, String>): WebSource {
        val client = OkHttpClient.Builder().addInterceptor(
            Interceptor { chain ->
                val (code, body) = answer(chain.request().url.encodedPath)
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                    .body(body.toResponseBody()).build()
            },
        ).build()
        return WebSource(SiteConfig(id = 1, name = "Shows", baseUrl = base, listingUrl = "$base/list", kindsVersion = 99), client)
    }

    private fun problem(answer: (String) -> Pair<Int, String>) =
        shouldThrow<WebSourceException> { runBlocking { source(answer).getPopularAnime(1) } }.message

    @Test
    fun `says what the site answered`() {
        problem { 503 to "" } shouldBe SiteProblems.http("Shows", 503)
        problem { 404 to "" } shouldBe SiteProblems.http("Shows", 404)
    }

    @Test
    fun `says when the site can't be reached`() {
        problem { throw SocketTimeoutException() } shouldBe "Shows took too long to answer. Try again in a moment."
        problem { throw IOException("reset") } shouldBe SiteProblems.unreachable("Shows", IOException())
    }

    @Test
    fun `a bot check is for the user to pass`() {
        problem { throw BotCheckException("failed", Exception()) } shouldBe SiteProblems.botCheck("Shows")
    }

    @Test
    fun `a site for browsers only isn't rendered to get in`() {
        problem { 200 to """<a href="/.within.website/x/cmd/anubis/api/imprint">Imprint</a>""" } shouldBe
            SiteProblems.browserOnly("Shows")
    }

    @Test
    fun `an unknown address keeps its own message`() {
        shouldThrow<UnknownHostException> { runBlocking { source { throw UnknownHostException() }.getPopularAnime(1) } }
    }

    @Test
    fun `tells an empty page from one without a list`() {
        problem { 200 to "<html><body></body></html>" } shouldBe SiteProblems.stayedEmpty("Shows")
        val icons = (1..12).joinToString("") { """<a href="$base/about/$it"></a>""" }
        problem { 200 to "<html><body>$icons</body></html>" } shouldBe SiteProblems.noList("Shows")
    }

    @Test
    fun `a search without results isn't a problem`(): Unit = runBlocking {
        source { 200 to "<html><body></body></html>" }.getSearchAnime(1, "nothing", AnimeFilterList()).animes.size shouldBe 0
    }
}
