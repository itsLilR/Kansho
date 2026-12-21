package dev.lilrajoo.kansho.tmdb

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class LibraryIndexTest {
    private fun hit(id: Long, title: String, year: Int?, type: MediaType = MediaType.Tv) =
        TmdbHit(id, type, title, null, year, null, null, 0.0)

    @Test fun `same tmdb id matches even with a different title`() {
        val idx = LibraryIndex(listOf(LibraryEntryInfo("Shingeki no Kyojin", tmdbId = 1429, type = MediaType.Tv)))
        idx.contains(hit(1429, "Attack on Titan", 2013)) shouldBe true
    }

    @Test fun `linked to another show never matches by name`() {
        val idx = LibraryIndex(listOf(LibraryEntryInfo("Dune", tmdbId = 100, type = MediaType.Movie)))
        idx.contains(hit(200, "Dune", 2021, MediaType.Movie)) shouldBe false
    }

    @Test fun `unlinked entry falls back to title and year`() {
        val idx = LibraryIndex(listOf(LibraryEntryInfo("Dune", year = 1984)))
        idx.contains(hit(1, "Dune", 2021, MediaType.Movie)) shouldBe false
        idx.contains(hit(2, "Dune", 1984, MediaType.Movie)) shouldBe true
    }

    @Test fun `unknown year or type still matches by title`() {
        val idx = LibraryIndex(listOf(LibraryEntryInfo("Naruto")))
        idx.contains(hit(3, "Naruto", 2002)) shouldBe true
    }

    @Test fun `known type must agree`() {
        val idx = LibraryIndex(listOf(LibraryEntryInfo("Dune", type = MediaType.Tv)))
        idx.contains(hit(4, "Dune", null, MediaType.Movie)) shouldBe false
    }

    @Test fun `same id but different media type is a different show`() {
        val idx = LibraryIndex(listOf(LibraryEntryInfo("X", tmdbId = 5, type = MediaType.Movie)))
        idx.contains(hit(5, "Y", null, MediaType.Tv)) shouldBe false
    }
}
// <-- KANSHO
