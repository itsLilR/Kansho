package dev.lilrajoo.kansho.websource

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class ShowKindTest {
    @Test fun `guesses the kind from the address`() {
        ShowKind.of("https://demo.example/movie/some-film-2024") shouldBe ShowKind.Movie
        ShowKind.of("https://demo.example/movies/abc") shouldBe ShowKind.Movie
        ShowKind.of("https://demo.example/tv/some-show") shouldBe ShowKind.Tv
        ShowKind.of("https://demo.example/series/abc/season-1") shouldBe ShowKind.Tv
        ShowKind.of("https://demo.example/watch/abc") shouldBe null
    }
}
// <-- KANSHO
