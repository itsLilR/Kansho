package dev.lilrajoo.kansho.tmdb

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate

// KANSHO -->
class DiscoverTest {
    private val today = LocalDate.of(2026, 5, 10)

    @Test fun `anime is animation from Japan`() {
        val r = DiscoverRows.request(DiscoverKind.Anime, DiscoverRow.Popular, today)
        r.path shouldBe "discover/tv"
        r.params["with_genres"] shouldBe "16"
        r.params["with_origin_country"] shouldBe "JP"
    }

    @Test fun `airing anime is the coming seven days`() {
        val r = DiscoverRows.request(DiscoverKind.Anime, DiscoverRow.Airing, today)
        r.params["air_date.gte"] shouldBe "2026-05-10"
        r.params["air_date.lte"] shouldBe "2026-05-17"
    }

    @Test fun `movies use cinema endpoints`() {
        DiscoverRows.request(DiscoverKind.Movies, DiscoverRow.Airing, today).path shouldBe "movie/now_playing"
        DiscoverRows.request(DiscoverKind.Movies, DiscoverRow.Upcoming, today).type shouldBe MediaType.Movie
        DiscoverRows.isCinemas(DiscoverKind.Movies, DiscoverRow.Airing) shouldBe true
    }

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
