package dev.lilrajoo.kansho.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class EpisodeQueryTest {
    private fun query(show: String, name: String, number: Float, onlyOne: Boolean = false) =
        SubtitleQuery.forEpisode(show, name, "", number, onlyOne)

    @Test
    fun `a plain episode is in season one`() {
        assertEquals(SubtitleQuery("Some Show", null, 1, 4), query("Some Show", "Episode 4", 4f))
    }

    @Test
    fun `a number with the season folded in is split`() {
        assertEquals(SubtitleQuery("Some Show", null, 2, 3), query("Some Show", "Part three", 20_003f))
    }

    @Test
    fun `the year is taken off the title and kept apart`() {
        assertEquals(SubtitleQuery("Some Show", 2019, 1, 1), query("Some Show (2019)", "Episode 1", 1f))
    }

    @Test
    fun `a single entry is a movie`() {
        assertEquals(SubtitleQuery("Some Film", 2001, null, null), query("Some Film (2001)", "Movie", 1f, onlyOne = true))
    }

    @Test
    fun `a season named in the title is used`() {
        assertEquals(SubtitleQuery("Some Show", null, 2, 5), query("Some Show Season 2", "Episode 5", 5f))
    }
}
