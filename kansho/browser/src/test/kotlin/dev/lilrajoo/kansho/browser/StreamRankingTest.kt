package dev.lilrajoo.kansho.browser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// KANSHO -->
class StreamRankingTest {
    private fun m(url: String, at: Long = 0) = CapturedMedia(url, "https://site.example/watch", emptyMap(), capturedAt = at)
    private fun best(vararg s: Pair<CapturedMedia, StreamFacts>) = StreamRanking.order(s.toList()).map { it.first.url }

    @Test
    fun `the episode wins over an ad that loaded first`() {
        val ad = m("https://ads.example/a.mp4") to StreamFacts(true, 30.0, 1080)
        val episode = m("https://cdn.example/e.m3u8") to StreamFacts(true, 1440.0, 720)
        assertEquals("https://cdn.example/e.m3u8", best(ad, episode).first())
    }

    @Test
    fun `of the same video the sharpest wins, then the newest`() {
        val sd = m("https://a.example/sd.m3u8", 3) to StreamFacts(true, 1440.0, 480)
        val hdOld = m("https://a.example/hd1.m3u8", 1) to StreamFacts(true, 1438.0, 1080)
        val hdNew = m("https://b.example/hd2.m3u8", 2) to StreamFacts(true, 1441.0, 1080)
        assertEquals(listOf("https://b.example/hd2.m3u8", "https://a.example/hd1.m3u8", "https://a.example/sd.m3u8"), best(sd, hdOld, hdNew))
    }

    @Test
    fun `a stream that did not answer goes last, one of unknown length beats an ad`() {
        val dead = m("https://a.example/dead.m3u8") to StreamFacts(false)
        val ad = m("https://a.example/ad.mp4") to StreamFacts(true, 20.0)
        val unknown = m("https://a.example/x.mpd") to StreamFacts(true)
        assertEquals(listOf("https://a.example/x.mpd", "https://a.example/ad.mp4", "https://a.example/dead.m3u8"), best(dead, ad, unknown))
    }

    @Test
    fun `reads master and media playlists`() {
        val master = StreamRanking.parseHls(
            "#EXTM3U\n#EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=9,BANDWIDTH=800000,RESOLUTION=1280x720\n720/i.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1920x1080\n/x/1080.m3u8\n",
            "https://cdn.example/v/master.m3u8",
        )!!
        assertEquals(listOf("https://cdn.example/v/720/i.m3u8", "https://cdn.example/x/1080.m3u8"), master.variants.map { it.url })
        assertEquals(listOf(800000L, 2000000L), master.variants.map { it.bandwidth })
        assertEquals(1080, master.variants[1].height)
        assertEquals(15.5, StreamRanking.parseHls("#EXTM3U\n#EXTINF:10,\na.ts\n#EXTINF:5.5,title\nb.ts\n#EXT-X-ENDLIST", "https://a.example/")!!.seconds)
        assertNull(StreamRanking.parseHls("<html>no</html>", "https://a.example/"))
    }

    @Test
    fun `lists the qualities and subtitles inside a stream`() {
        val muxed = StreamRanking.parseHls(
            "#EXTM3U\n#EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID=\"s\",NAME=\"English, CC\",LANGUAGE=\"en\",URI=\"en/i.m3u8\"\n" +
                "#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=1280x720\n720.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=700000,RESOLUTION=1280x720\n720b.m3u8\n" +
                "#EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1920x1080\n1080.m3u8\n",
            "https://a.example/v/m.m3u8",
        )!!
        assertEquals(
            listOf(StreamQuality(1080, 2_000_000, "https://a.example/v/1080.m3u8"), StreamQuality(720, 800_000, "https://a.example/v/720.m3u8")),
            muxed.qualities(),
        )
        assertEquals(listOf(StreamSubtitle("https://a.example/v/en/i.m3u8", "English, CC")), muxed.subtitles)
        // With the sound in a playlist of its own a quality can't be played by its address alone.
        val apart = StreamRanking.parseHls(
            "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1,RESOLUTION=1x360,AUDIO=\"a\"\na.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=2,RESOLUTION=1x480,AUDIO=\"a\"\nb.m3u8\n",
            "https://a.example/m.m3u8",
        )!!
        assertEquals(listOf(StreamQuality(480, 2), StreamQuality(360, 1)), apart.qualities())
    }

    @Test
    fun `reads the height from an address`() {
        assertEquals(720, StreamRanking.heightInUrl("https://a.example/v/720p/index.m3u8?t=1080"))
        assertNull(StreamRanking.heightInUrl("https://a.example/v/91080x/index.m3u8"))
    }

    @Test
    fun `reads a DASH length`() {
        assertEquals(StreamFacts(true, 3723.5, 1080), StreamRanking.parseDash("""<MPD mediaPresentationDuration="PT1H2M3.5S"><Representation height="720"/><Representation height="1080"/>"""))
    }

    @Test
    fun `only streams since the last navigation are offered`() {
        val all = listOf(m("https://a.example/ep1.m3u8", 1_000), m("https://b.example/ep2.m3u8", 60_000))
        assertEquals(listOf("https://b.example/ep2.m3u8"), MediaStreams.forPage(all, "https://site.example/ep2", "site.example", 50_000).map { it.url })
        // Nothing new yet: better the older ones than no button.
        assertEquals(2, MediaStreams.forPage(all, "https://site.example/ep2", "site.example", 90_000).size)
    }

    @Test
    fun `subtitle files keep their language, thumbnails and pieces are left out`() {
        val urls = listOf("https://a.example/s/show.en.vtt?x=1", "https://a.example/s/French.srt", "https://a.example/thumbnails.vtt") +
            (1..6).map { "https://a.example/p/sub$it.vtt" }
        val out = PageSubtitles.usable(urls.map { m(it) })
        assertEquals(listOf("en", "fr"), out.map { PageSubtitles.language(it.url) })
        assertEquals("", PageSubtitles.language("https://a.example/8812.vtt"))
    }

    @Test
    fun `an ad file next to the video does not hide it`() {
        val out = MediaStreams.distinct(listOf(m("https://cdn.example/v/ad.mp4"), m("https://cdn.example/v/ep/720p/index.m3u8")))
        assertEquals(2, out.size)
    }
}
// <-- KANSHO
