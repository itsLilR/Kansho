package dev.lilrajoo.kansho.tmdb

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class DiscoverTest {
    @Test fun `titles normalise`() {
        TitleKey.normalise("Dune: Part Two (2024)") shouldBe "dune part two"
        TitleKey.normalise("  ONE-PUNCH   Man ") shouldBe "one punch man"
    }

    @Test fun `merge joins same title, respects differing years`() {
        data class I(val t: String, val y: Int?)
        val merged = TitleKey.merge(
            listOf(I("Dune", 2021), I("dune", null), I("Dune", 1984), I("Other", null)),
            { it.t },
            { it.y },
        )
        merged.map { it.first.t } shouldBe listOf("Dune", "Dune", "Other")
        merged[0].second.size shouldBe 1
    }
}
// <-- KANSHO
