package dev.lilrajoo.kansho.player

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BurnedInSubtitlesTest {
    private fun likely(
        tracks: Boolean = false,
        askedBefore: Boolean = false,
        categories: List<String> = emptyList(),
        genres: List<String> = emptyList(),
        audio: List<String> = emptyList(),
        extension: Boolean = false,
        page: String = "",
    ) = BurnedInSubtitles.likely(tracks, askedBefore, categories, genres, audio, extension, page)

    @Test
    fun `anime without any track is left alone`() {
        assertTrue(likely(extension = true))
        assertTrue(likely(categories = listOf("Anime movies")))
        assertTrue(likely(genres = listOf("Anime")))
        assertTrue(likely(audio = listOf("jpn")))
        assertTrue(likely(page = "Watch anime online"))
    }

    @Test
    fun `TV shows and movies are still looked up`() {
        assertFalse(likely())
        assertFalse(likely(categories = listOf("TV shows"), extension = true))
        assertFalse(likely(genres = listOf("Animation"), audio = listOf("eng")))
    }

    @Test
    fun `a track or an earlier choice means they are wanted`() {
        assertFalse(likely(tracks = true, extension = true))
        assertFalse(likely(askedBefore = true, categories = listOf("Anime")))
    }
}
