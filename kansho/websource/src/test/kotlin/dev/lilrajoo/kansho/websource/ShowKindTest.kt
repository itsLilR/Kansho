package dev.lilrajoo.kansho.websource

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class ShowKindTest {
    @Test
    fun `reads addresses that name TMDB`() {
        val movie = "https://shows.example/media/tmdb-movie-438631-dune"
        ShowKind.of(movie) shouldBe ShowKind.Movie
        ShowKind.of("https://shows.example/media/tmdb-tv-1399-some-show") shouldBe ShowKind.Tv
        TitleAddress.parts(movie)?.prefix shouldBe "https://shows.example/media/tmdb-movie-"
        TitleAddress.parts(movie)?.id shouldBe 438631L
        TitleAddress.parts(movie)?.slug shouldBe "dune"
    }

    @Test fun `guesses the kind from the address`() {
        ShowKind.of("https://demo.example/movie/some-film-2024") shouldBe ShowKind.Movie
        ShowKind.of("https://demo.example/movies/abc") shouldBe ShowKind.Movie
        ShowKind.of("https://demo.example/tv/some-show") shouldBe ShowKind.Tv
        ShowKind.of("https://demo.example/series/abc/season-1") shouldBe ShowKind.Tv
        ShowKind.of("https://demo.example/watch/abc") shouldBe null
    }
}
// <-- KANSHO
