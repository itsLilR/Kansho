package dev.lilrajoo.kansho.tmdb

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate

// KANSHO -->
class NextEpisodeTest {
    private val today = LocalDate.of(2026, 5, 10)

    @Test fun `parses next episode and ignores a null one`() {
        NextEpisode.parse("""{"id":1,"next_episode_to_air":{"season_number":2,"episode_number":5,"air_date":"2026-05-13"}}""") shouldBe
            NextEpisode(2, 5, "2026-05-13")
        NextEpisode.parse("""{"id":1,"next_episode_to_air":null}""") shouldBe null
        NextEpisode.parse("""{"id":1}""") shouldBe null
        NextEpisode.parse("""{"id":1,"next_episode_to_air":{"season_number":1,"episode_number":1,"air_date":null}}""") shouldBe null
    }

    @Test fun `counts days and drops past dates`() {
        NextEpisode(2, 5, "2026-05-13").daysUntil(today) shouldBe 3
        NextEpisode(2, 5, "2026-05-10").daysUntil(today) shouldBe 0
        NextEpisode(2, 5, "2026-05-09").daysUntil(today) shouldBe null
        NextEpisode(2, 5, "soon").daysUntil(today) shouldBe null
    }

    @Test fun `cache encoding round trips`() {
        NextEpisode.decode(NextEpisode(2, 5, "2026-05-13").encode()) shouldBe NextEpisode(2, 5, "2026-05-13")
        NextEpisode.decode(NextEpisode.NONE) shouldBe null
    }
}
// <-- KANSHO
