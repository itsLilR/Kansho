package dev.lilrajoo.kansho.servers

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class ServerOrderTest {
    private val names = listOf("Vidstream", "MegaCloud", "Doodstream HD", "Streamtape")
    private val all = listOf(true, true, true, true)

    @Test fun `no preferences means no opinion`() {
        ServerOrder.pick(names, all, ServerRanking(null, emptyList())) shouldBe null
        ServerOrder.pick(names, all, ServerRanking(null, listOf("Unknown"))) shouldBe null
    }

    @Test fun `user order decides, unlisted come last`() {
        ServerOrder.pick(names, all, ServerRanking(null, listOf("Streamtape", "MegaCloud"))) shouldBe 3
    }

    @Test fun `remembered series choice beats the site order`() {
        ServerOrder.pick(names, all, ServerRanking("megacloud", listOf("Streamtape"))) shouldBe 1
    }

    @Test fun `fallback walks the list when servers fail`() {
        val ranking = ServerRanking(null, listOf("Streamtape", "MegaCloud", "Doodstream"))
        var usable = all
        ServerOrder.pick(names, usable, ranking) shouldBe 3
        usable = listOf(true, true, true, false)
        ServerOrder.pick(names, usable, ranking) shouldBe 1
        usable = listOf(true, false, true, false)
        ServerOrder.pick(names, usable, ranking) shouldBe 2
        usable = listOf(true, false, false, false)
        ServerOrder.pick(names, usable, ranking) shouldBe null // only unranked left: caller's default takes over
    }

    @Test fun `names match loosely but not on short fragments`() {
        ServerOrder.matches("Doodstream HD", "doodstream") shouldBe true
        ServerOrder.matches("Vid", "Vidstream") shouldBe false
        ServerOrder.matches("", "x") shouldBe false
    }

    @Test fun `reordering and encoding`() {
        val o = listOf("A", "B", "C")
        ServerOrder.move(o, "C", up = true) shouldBe listOf("A", "C", "B")
        ServerOrder.move(o, "A", up = true) shouldBe o
        ServerOrder.decode(ServerOrder.encode(o) + "\n\nA") shouldBe o
    }
}
// <-- KANSHO
