package dev.lilrajoo.kansho.websource

import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.network.NetworkHelper
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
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

/** What the player gets when an episode of an added site is opened. */
class EpisodeVideoTest {
    private val base = "https://shows.example"
    private val asked = mutableListOf<String>()

    @BeforeEach
    fun setup() {
        Injekt = InjektScope(DefaultRegistrar())
        Injekt.addSingleton<NetworkHelper>(mockk { every { defaultUserAgentProvider() } returns "test" })
    }

    private fun source(page: String, code: Int = 200) = WebSource(
        SiteConfig(id = 1, name = "Shows", baseUrl = base, listingUrl = base),
        OkHttpClient.Builder().addInterceptor { chain ->
            asked += chain.request().url.toString()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("-")
                .body("<html><body>$page</body></html>".toResponseBody()).build()
        }.build(),
    )

    private fun episode(address: String) = SEpisode.create().apply {
        url = address
        name = "Episode 1"
    }

    @Test
    fun `the player is given the video from the episode's own address`(): Unit = runBlocking {
        val site = source("""<video src="/files/1.mp4"></video>""")
        val hosters = site.getHosterList(episode("$base/tv/5/1/1"))
        hosters.single().videoList!!.map { it.videoUrl }.shouldContainExactly("$base/files/1.mp4")
        site.getHosterList(episode("/tv/5/1/2"))
        asked.shouldContainExactly("$base/tv/5/1/1", "$base/tv/5/1/2")
    }

    @Test
    fun `a video only the site's own player can show leads to its page`(): Unit = runBlocking {
        val address = "$base/tv/5/1/1"
        shouldThrow<BrowserOnlyVideoException> { source("""<iframe src="https://player.example/5"></iframe>""").getHosterList(episode(address)) }
            .url shouldBe address
        shouldThrow<BrowserOnlyVideoException> { source("<div id=app></div>").getHosterList(episode("/tv/5/1/1")) }.url shouldBe address
    }
}
