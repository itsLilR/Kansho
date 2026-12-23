package dev.lilrajoo.kansho.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

// KANSHO -->
class TitleMatchTest {
    @TempDir
    lateinit var dir: File

    @Test
    fun `punctuation, case and accents do not matter`() {
        assertTrue(TitleMatch.same("Re:Zero", "Re Zero", 1))
        assertTrue(TitleMatch.same("Frieren: Beyond Journey's End", "Frieren Beyond Journeys End", 1))
        assertTrue(TitleMatch.same("Pokémon", "POKEMON", 1))
        assertTrue(TitleMatch.same("The Promised Neverland", "Promised Neverland", 1))
        assertTrue(TitleMatch.same("Shuumatsu no Valkyrie", "Shumatsu no Valkyrie", 1))
        assertTrue(TitleMatch.same("Tom & Jerry", "Tom and Jerry", null))
    }

    @Test
    fun `season markers in any wording mean the same season`() {
        assertTrue(TitleMatch.same("Foo 2nd Season", "Foo", 2))
        assertTrue(TitleMatch.same("Foo Season 2", "Foo", 2))
        assertTrue(TitleMatch.same("Foo II", "Foo", 2))
        assertTrue(TitleMatch.same("Foo 2", "Foo", 2))
        assertTrue(TitleMatch.same("Foo Second Season", "Foo S2", 2))
        assertEquals(3, TitleMatch.parse("Foo Third Season").season)
        assertEquals("Foo", TitleMatch.parse("Foo 2nd Season").display.let { it.replaceFirstChar(Char::uppercase) })
    }

    @Test
    fun `another season or another show never matches`() {
        assertFalse(TitleMatch.same("Foo 2nd Season", "Foo", 1))
        assertFalse(TitleMatch.same("Foo", "Foo 2nd Season", 1))
        assertFalse(TitleMatch.same("Foo", "Foo 2", 1))
        assertFalse(TitleMatch.same("Foo Season 3", "Foo Season 2", 3))
        assertFalse(TitleMatch.same("Foo Part 2", "Foo", 1))
        assertFalse(TitleMatch.same("Foo", "Foo Part 2", 1))
        assertFalse(TitleMatch.same("Foo", "Foo: The Movie", 1))
        assertFalse(TitleMatch.same("Foo", "Bar", 1))
        assertFalse(TitleMatch.same("Naruto", "Naruto Shippuden", 1))
        assertFalse(TitleMatch.same("", "", 1))
        // A sequel film is not the first one.
        assertFalse(TitleMatch.same("Cars", "Cars 2", null))
        assertTrue(TitleMatch.same("Cars 2", "Cars 2", null))
    }

    @Test
    fun `a title with its own season in the name is looked up from episode one`() {
        val online = OnlineSubtitles(okhttp3.OkHttpClient(), dir)
        val metas = listOf(OnlineSubtitles.Meta("tt1", "Foo 2nd Season", "2021"), OnlineSubtitles.Meta("tt2", "Foo", "2019"))
        assertEquals("tt2", online.exactMatch(metas, SubtitleQuery("Foo", null, 1, 3), "Foo")?.id)
        assertEquals("tt1", online.exactMatch(metas, SubtitleQuery("Foo", null, 2, 3), "Foo")?.id)
        assertEquals("tt1", online.exactMatch(metas, SubtitleQuery("Foo", null, 2, 3), "Foo 2nd Season")?.id)
        assertNull(online.exactMatch(metas, SubtitleQuery("Foo", null, 2, 3), "Foo 3rd Season"))
        assertNull(online.exactMatch(metas, SubtitleQuery("Bar", null, 1, 3), "Bar"))
    }

    @Test
    fun `a name that ends in a number of its own still matches itself`() {
        assertTrue(TitleMatch.same("Babylon 5", "Babylon 5", 1))
        assertTrue(TitleMatch.same("Babylon 5", "Babylon 5", 3))
        assertTrue(TitleMatch.same("Blake's 7", "Blakes 7", 2))
        assertFalse(TitleMatch.same("Babylon 5", "Babylon", 1))
        assertFalse(TitleMatch.same("Babylon 5", "Babylon 4", 1))
        assertFalse(TitleMatch.same("Foo Part 2", "Foo Part 3", 1))
        val online = OnlineSubtitles(okhttp3.OkHttpClient(), dir)
        val metas = listOf(OnlineSubtitles.Meta("tt5", "Babylon 5", "1994"))
        assertEquals("tt5", online.exactMatch(metas, SubtitleQuery("Babylon 5", null, 3, 2), "Babylon 5")?.id)
    }

    @Test
    fun `only a season said in words is read from a title`() {
        assertEquals(2 to "Some Show", TitleMatch.explicitSeason("Some Show Season 2"))
        assertEquals(2 to "Some Show", TitleMatch.explicitSeason("Some Show 2nd Season"))
        assertEquals(3 to "Some Show", TitleMatch.explicitSeason("Some Show Third Season"))
        assertNull(TitleMatch.explicitSeason("Babylon 5"))
        assertNull(TitleMatch.explicitSeason("Blake's 7"))
        assertNull(TitleMatch.explicitSeason("Some Show"))
    }

    @Test
    fun `a movie with a number is found before the one without`() {
        val online = OnlineSubtitles(okhttp3.OkHttpClient(), dir)
        val metas = listOf(OnlineSubtitles.Meta("tt1", "Cars", "2006"), OnlineSubtitles.Meta("tt2", "Cars 2", "2011"))
        assertEquals("tt2", online.pick(metas, SubtitleQuery("Cars 2"))?.id)
        assertEquals("tt1", online.pick(metas, SubtitleQuery("Cars"))?.id)
        assertEquals("tt2", online.pick(metas.reversed(), SubtitleQuery("Cars 2"))?.id)
    }

    @Test
    fun `only a subtitle file of its own can be matched to the sound`() {
        val file = File(dir, "a.srt").apply { writeText("x") }
        assertTrue(LocalSubtitles.readable(true, file.absolutePath, emptySet()))
        assertTrue(LocalSubtitles.readable(true, "fd://12", setOf("fd://12")))
        assertFalse(LocalSubtitles.readable(true, "fd://12", emptySet()))
        assertFalse(LocalSubtitles.readable(false, file.absolutePath, setOf(file.absolutePath)))
        assertFalse(LocalSubtitles.readable(null, null, emptySet()))
        assertFalse(LocalSubtitles.readable(true, File(dir, "none.srt").absolutePath, emptySet()))
        assertTrue(LocalSubtitles.changes(SubtitleSync.Fit(1.0, 1.5, 0.0, 0.5)))
        assertTrue(LocalSubtitles.changes(SubtitleSync.Fit(25 / 23.976, 0.0, 0.0, 0.5)))
        assertFalse(LocalSubtitles.changes(SubtitleSync.Fit(1.0, 0.1, 0.0, 0.5)))
    }
}
// <-- KANSHO
