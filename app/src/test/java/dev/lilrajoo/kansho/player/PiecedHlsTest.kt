// KANSHO -->
package dev.lilrajoo.kansho.player

import dev.lilrajoo.kansho.browser.PiecedHls
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PiecedHlsTest {

    private val media = """
        #EXTM3U
        #EXT-X-MAP:URI="i.mp4"
        #EXTINF:4.004,
        a.m4s
        #EXTINF:2.0,
        b.m4s
        #EXT-X-ENDLIST
    """.trimIndent()

    private fun quoted(path: String) = "https://v.example/$path".let { "%${it.length}%$it" }

    private fun list(dir: String) = "!mp4_dash,init=${quoted("$dir/i.mp4")};" +
        "${quoted("$dir/a.m4s")},length=4.004;${quoted("$dir/b.m4s")},length=2.0"

    private val master = """
        #EXTM3U
        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",NAME="Commentary",LANGUAGE="en",URI="com/p.m3u8"
        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",NAME="English, 5.1",LANGUAGE="en",DEFAULT=YES,URI="en/p.m3u8"
        #EXT-X-STREAM-INF:BANDWIDTH=800,AUDIO="a"
        low/p.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=3000,AUDIO="a"
        high/p.m3u8
    """.trimIndent()

    private fun build(bitrate: Long? = null, text: (String) -> String? = { media }) =
        PiecedHls.build("https://v.example/m.m3u8", bitrate) { if (it.endsWith("/m.m3u8")) master else text(it) }

    @Test
    fun `best quality with the default sound first`() {
        build() shouldBe "edl://${list("high")};" +
            "!new_stream;!track_meta,lang=%2%en,title=%12%English, 5.1;${list("en")};" +
            "!new_stream;!track_meta,lang=%2%en,title=%10%Commentary;${list("com")}"
    }

    @Test
    fun `a chosen quality is the best one up to its bitrate`() {
        build(bitrate = 1000)!!.startsWith("edl://${list("low")};") shouldBe true
    }

    @Test
    fun `a playlist of its own works without a master`() {
        PiecedHls.build("https://v.example/x/p.m3u8") { media } shouldBe "edl://${list("x")}"
    }

    @Test
    fun `anything else is left to the player`() {
        build { media.replace("#EXT-X-MAP:URI=\"i.mp4\"\n", "") } shouldBe null
        build { media.replace("#EXT-X-ENDLIST", "") } shouldBe null
        build { "#EXT-X-KEY:METHOD=AES-128,URI=\"k\"\n$media" } shouldBe null
        build { if ("/en/" in it) null else media } shouldBe null
    }
}
// <-- KANSHO
