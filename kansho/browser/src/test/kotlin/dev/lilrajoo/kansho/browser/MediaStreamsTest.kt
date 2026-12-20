package dev.lilrajoo.kansho.browser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// KANSHO -->
class MediaStreamsTest {
    private fun m(url: String) = CapturedMedia(url, "https://site.example/watch", emptyMap())

    @Test
    fun `the same playlist through several requests shows once, newest token`() {
        val out = MediaStreams.distinct(
            listOf(m("https://cdn.example/v/playlist.m3u8?t=1"), m("https://cdn.example/v/playlist.m3u8?t=2#x"), m("https://cdn.example/v/playlist.m3u8")),
        )
        assertEquals(listOf("https://cdn.example/v/playlist.m3u8"), out.map { it.url })
    }

    @Test
    fun `a master wins over its variants`() {
        val out = MediaStreams.distinct(
            listOf(
                m("https://cdn.example/v/master.m3u8"),
                m("https://cdn.example/v/720p/index.m3u8"),
                m("https://cdn.example/v/chunklist_480.m3u8"),
            ),
        )
        assertEquals(listOf("https://cdn.example/v/master.m3u8"), out.map { it.url })
    }

    @Test
    fun `different videos on different hosts are all kept`() {
        val out = MediaStreams.distinct(listOf(m("https://a.example/one.mp4"), m("https://b.example/two.m3u8")))
        assertEquals(2, out.size)
    }
}
// <-- KANSHO
