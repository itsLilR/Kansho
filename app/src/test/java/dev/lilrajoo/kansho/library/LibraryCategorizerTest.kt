package dev.lilrajoo.kansho.library

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class LibraryCategorizerTest {
    @Test
    fun `tmdb movie is a movie`() {
        LibraryCategorizer.classify(CategorizerHints(tmdbIsMovie = true, tmdbGenres = listOf("Drama"))) shouldBe ShowKind.Movies
    }

    @Test
    fun `tmdb tv is tv`() {
        LibraryCategorizer.classify(CategorizerHints(tmdbIsMovie = false, tmdbGenres = listOf("Drama"))) shouldBe ShowKind.Tv
    }

    @Test
    fun `animation from japan is anime even for a movie`() {
        LibraryCategorizer.classify(
            CategorizerHints(tmdbIsMovie = true, tmdbGenres = listOf("Animation"), originJapan = true),
        ) shouldBe ShowKind.Anime
    }

    @Test
    fun `western animation stays tv`() {
        LibraryCategorizer.classify(
            CategorizerHints(tmdbIsMovie = false, tmdbGenres = listOf("Animation"), originJapan = false),
        ) shouldBe ShowKind.Tv
    }

    @Test
    fun `unknown origin animation uses source anime hint`() {
        val g = listOf("Animation")
        LibraryCategorizer.classify(CategorizerHints(tmdbIsMovie = false, tmdbGenres = g, sourceGenres = listOf("Anime"))) shouldBe ShowKind.Anime
        LibraryCategorizer.classify(CategorizerHints(tmdbIsMovie = false, tmdbGenres = g)) shouldBe ShowKind.Tv
    }

    @Test
    fun `source hints without tmdb`() {
        LibraryCategorizer.classify(CategorizerHints(sourceGenres = listOf("Anime"))) shouldBe ShowKind.Anime
        LibraryCategorizer.classify(CategorizerHints(sourceGenres = listOf("Film"))) shouldBe ShowKind.Movies
        LibraryCategorizer.classify(CategorizerHints(episodeCount = 1)) shouldBe ShowKind.Movies
        LibraryCategorizer.classify(CategorizerHints(episodeCount = 12)) shouldBe ShowKind.Tv
    }
}
// <-- KANSHO
