package dev.lilrajoo.kansho.player

import eu.kanade.tachiyomi.animesource.model.Track
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

// KANSHO -->
class StandalonePlayTest {
    private val play = StandalonePlay(
        "Title",
        "site.example",
        listOf(
            StandaloneStream("https://cdn.example/a.m3u8", mapOf("Referer" to "https://site.example/", "Cookie" to "a=b; c=d"), "1080p", true),
            StandaloneStream("https://cdn.example/b.mp4", emptyMap(), "480p", false),
        ),
        listOf(Track("https://cdn.example/s.vtt", "en")),
        "https://site.example/ep1",
    )

    @Test
    fun `survives the trip through an intent`() {
        assertEquals(play, StandalonePlay.decode(play.encode()))
        assertNull(StandalonePlay.decode("nonsense"))
    }

    @Test
    fun `videos keep their own headers, best first, playlists from the start`() {
        val v = play.videos()
        assertEquals("a=b; c=d", v[0].headers!!["Cookie"])
        assertTrue(v[0].preferred)
        assertFalse(v[1].preferred)
        assertEquals(listOf("demuxer-lavf-o" to "live_start_index=0"), v[0].mpvArgs)
        assertTrue(v[1].mpvArgs.isEmpty())
        val one = play.copy(streams = listOf(play.streams[0].copy(bitrate = 800_000))).videos().single()
        assertTrue(("hls-bitrate" to "800000") in one.mpvArgs)
        assertEquals("en", v[1].subtitleTracks.single().lang)
    }

    @Test
    fun `only a position worth resuming is offered`() {
        assertFalse(StandalonePositions.worthKeeping(30, 1400))
        assertTrue(StandalonePositions.worthKeeping(600, 1400))
        assertFalse(StandalonePositions.worthKeeping(1390, 1400))
        assertNull(StandalonePositions(InMemoryPreferenceStore()).get("https://site.example/ep1"))
    }

    @Test
    fun `subtitles turned off stay off for that page only`() {
        val positions = StandalonePositions(InMemoryPreferenceStore())
        positions.setSubtitlesOff("https://site.example/ep1", true)
        assertTrue(positions.subtitlesOff("https://site.example/ep1#t=5"))
        assertFalse(positions.subtitlesOff("https://site.example/ep2"))
        positions.setSubtitlesOff("https://site.example/ep1", false)
        assertFalse(positions.subtitlesOff("https://site.example/ep1"))
    }
}
// <-- KANSHO
