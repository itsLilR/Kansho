package dev.lilrajoo.kansho.websource

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class TitleCleanerTest {
    @Test fun `strips site name after dash or pipe`() {
        TitleCleaner.clean("Dune: Part Two - MovieHub", "MovieHub") shouldBe "Dune: Part Two"
        TitleCleaner.clean("Dune | MovieHub", "MovieHub") shouldBe "Dune"
        TitleCleaner.clean("MovieHub - Dune", "MovieHub") shouldBe "Dune"
    }

    @Test fun `strips watch online free decoration`() {
        TitleCleaner.clean("Watch Dune Online Free") shouldBe "Dune"
        TitleCleaner.clean("Watch Dune (2021) Full Movie Online Free in HD") shouldBe "Dune (2021)"
        TitleCleaner.clean("Watch Bleach Online") shouldBe "Bleach"
        TitleCleaner.clean("Dune Online Free") shouldBe "Dune"
    }

    @Test fun `guesses decoration without a site name`() {
        TitleCleaner.clean("Naruto - 9anime.to") shouldBe "Naruto"
        TitleCleaner.clean("Naruto | Watch Anime Online") shouldBe "Naruto"
        TitleCleaner.clean("Naruto - Watch Online Free | FlixHQ") shouldBe "Naruto"
    }

    @Test fun `leaves real titles alone`() {
        TitleCleaner.clean("Spider-Man: Into the Spider-Verse") shouldBe "Spider-Man: Into the Spider-Verse"
        TitleCleaner.clean("Attack on Titan - The Final Season") shouldBe "Attack on Titan - The Final Season"
        TitleCleaner.clean("Free Guy") shouldBe "Free Guy"
        TitleCleaner.clean("The Watch") shouldBe "The Watch"
        TitleCleaner.clean("  ") shouldBe "  "
    }

    @Test fun `never returns empty`() {
        TitleCleaner.clean("Watch Online Free").isNotEmpty() shouldBe true
    }
}
// <-- KANSHO
