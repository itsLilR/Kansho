package dev.lilrajoo.kansho.player

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.api.io.TempDir
import java.io.File

// KANSHO -->
class OnlineSubtitlesTest {
    @TempDir
    lateinit var dir: File

    private val online by lazy { OnlineSubtitles(OkHttpClient(), dir) }

    @Test
    fun `reads show, season and episode from titles and addresses`() {
        assertEquals(
            SubtitleQuery("The Mentalist", 2008, 2, 5),
            SubtitleQuery.guess("The Mentalist (2008) Season 1 - Watch Free", "https://a.example/watch/tv/5920/2/5"),
        )
        assertEquals(SubtitleQuery("Some Show", null, 3, 7), SubtitleQuery.guess("Some Show S03E07 - Site"))
        assertEquals(SubtitleQuery("Some Show", null, 1, 12), SubtitleQuery.guess("Watch Some Show Episode 12 English Subbed"))
        assertEquals(SubtitleQuery("Some Show", null, 2, 4), SubtitleQuery.guess("Some Show", "https://a.example/some-show/season-2-episode-4"))
        assertEquals(SubtitleQuery("Some Show", null, 1, 5), SubtitleQuery.guess("Episode 5 - Some Show"))
        assertEquals(SubtitleQuery("Some Film", 2010), SubtitleQuery.guess("Some Film (2010)", "https://a.example/watch/movie/27205"))
    }

    @Test
    fun `the exact title wins, then its year`() {
        val metas = listOf(
            OnlineSubtitles.Meta("tt1", "Title: The Junior", "2015"),
            OnlineSubtitles.Meta("tt2", "Title", "1990"),
            OnlineSubtitles.Meta("tt3", "Title", "2013–2023"),
        )
        assertEquals("tt3", online.pick(metas, SubtitleQuery("title", 2013))?.id)
        assertEquals("tt2", online.pick(metas, SubtitleQuery("title"))?.id)
        assertEquals("tt1", online.pick(metas, SubtitleQuery("Titel"))?.id)
    }

    @Test
    fun `a subtitle cut into pieces becomes one file without repeats`() {
        val a = "WEBVTT\nX-TIMESTAMP-MAP=MPEGTS:900000,LOCAL:00:00:00.000\n\n1\n00:00:01.000 --> 00:00:02.000\nHi\n\n2\n00:00:05.000 --> 00:00:07.000\nBoth"
        val b = "WEBVTT\r\n\r\n00:00:05.000 --> 00:00:07.000\r\nBoth\r\n\r\n00:00:08.000 --> 00:00:09.000\r\nBye"
        assertEquals(
            "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n\n00:00:05.000 --> 00:00:07.000\nBoth\n\n00:00:08.000 --> 00:00:09.000\nBye\n",
            OnlineSubtitles.joinVtt(listOf(a, b)),
        )
    }

    @Test
    fun `languages are named`() {
        assertEquals("English", OnlineSubtitle.languageName("eng"))
        assertTrue(OnlineSubtitle.isLanguage("jpn", "ja"))
        val languages = languageOrder(listOf("spa", "eng", "ara", "ger"))
        assertEquals(listOf("ara", "eng", "ger", "spa"), languages)
        assertEquals("eng", startLanguage(languages, emptyList()))
        assertEquals("spa", startLanguage(languages, listOf("es")))
        assertEquals("ara", startLanguage(listOf("ara", "deu"), listOf("eng")))
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "LIVE_API", matches = "1")
    fun `finds and downloads real subtitles`(): Unit = runBlocking {
        val series = online.find(SubtitleQuery("Breaking Bad", 2008, 1, 1))!!
        println("${series.matched}: ${series.subtitles.size}")
        assertTrue(series.subtitles.any { it.lang == "eng" })
        val file = online.download(series.subtitles.first { it.lang == "eng" }.url)
        assertEquals("srt", file.extension)
        assertTrue(file.readText().contains("-->"))
        assertTrue(online.find(SubtitleQuery("Inception", 2010))!!.subtitles.isNotEmpty())
        assertTrue(online.find(SubtitleQuery("Frieren: Beyond Journey's End", null, 1, 3))!!.subtitles.isNotEmpty())
    }
}
// <-- KANSHO
