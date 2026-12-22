package dev.lilrajoo.kansho.sources

import dev.lilrajoo.kansho.web.AdHosts
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class AdHostsTest {
    private val hosts =
        AdHosts(sequenceOf("# a comment", "127.0.0.1 localhost", "127.0.0.1 ads.test", "", "0.0.0.0 track.example"))

    @Test
    fun `blocks listed servers and what is below them`() {
        hosts.blocks("ads.test", "shows.example") shouldBe true
        hosts.blocks("cdn.ADS.test", "shows.example") shouldBe true
    }

    @Test
    fun `leaves other servers alone`() {
        hosts.blocks("badads.test", "shows.example") shouldBe false
        hosts.blocks("api.shows.example", "shows.example") shouldBe false
        hosts.blocks("localhost", "shows.example") shouldBe false
    }

    @Test
    fun `never blocks the site itself`() {
        hosts.blocks("api.ads.test", "www.ads.test") shouldBe false
    }
}
