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
    fun `animation from japan is anime, films are anime movies`() {
        LibraryCategorizer.classify(
            CategorizerHints(tmdbIsMovie = false, tmdbGenres = listOf("Animation"), originJapan = true),
        ) shouldBe ShowKind.Anime
        LibraryCategorizer.classify(
            CategorizerHints(tmdbIsMovie = true, tmdbGenres = listOf("Animation"), originJapan = true),
        ) shouldBe ShowKind.AnimeMovies
    }

    @Test
    fun `legacy mapping collapses anime movies into anime`() {
        LibraryCategorizer.legacy(ShowKind.AnimeMovies) shouldBe ShowKind.Anime
        LibraryCategorizer.legacy(ShowKind.Tv) shouldBe ShowKind.Tv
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
        LibraryCategorizer.classify(CategorizerHints(sourceGenres = listOf("Anime"), episodeCount = 1)) shouldBe ShowKind.AnimeMovies
        LibraryCategorizer.classify(CategorizerHints(sourceGenres = listOf("Film"))) shouldBe ShowKind.Movies
        LibraryCategorizer.classify(CategorizerHints(episodeCount = 1)) shouldBe ShowKind.Movies
        LibraryCategorizer.classify(CategorizerHints(episodeCount = 12)) shouldBe ShowKind.Tv
    }

    @Test
    fun `origin country maps to japan flag`() {
        LibraryCategorizer.originJapan(emptyList()) shouldBe null
        LibraryCategorizer.originJapan(listOf("JP")) shouldBe true
        LibraryCategorizer.originJapan(listOf("US", "jp")) shouldBe true
        LibraryCategorizer.originJapan(listOf("US")) shouldBe false
    }

    @Test
    fun `western animation is tv not anime`() {
        val h = CategorizerHints(
            tmdbIsMovie = false,
            tmdbGenres = listOf("Animation"),
            originJapan = false,
            sourceGenres = listOf("Anime"),
        )
        LibraryCategorizer.classify(h) shouldBe ShowKind.Tv
    }
}
// <-- KANSHO
