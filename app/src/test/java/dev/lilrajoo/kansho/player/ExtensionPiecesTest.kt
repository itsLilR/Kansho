// KANSHO -->
package dev.lilrajoo.kansho.player

import dev.lilrajoo.kansho.browser.PiecedHls
import io.kotest.matchers.shouldBe
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Test

class ExtensionPiecesTest {

    private val media = """
        #EXTM3U
        #EXT-X-MAP:URI="i.mp4"
        #EXTINF:4.0,
        a.m4s
        #EXT-X-ENDLIST
    """.trimIndent()

    private fun response(body: String, code: Int = 200, cookie: String? = null) = Response.Builder()
        .request(Request.Builder().url("https://v.example/p.m3u8").build())
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("")
        .apply { cookie?.let { header("Set-Cookie", it) } }
        .body(body.toResponseBody())
        .build()

    @Test
    fun `only addresses naming a playlist are read first`() {
        ExtensionPieces.worthTrying("https://v.example/p.m3u8?t=1", emptyList()) shouldBe true
        ExtensionPieces.worthTrying("http://127.0.0.1:8080/proxy?url=p.M3U8", emptyList()) shouldBe true
        ExtensionPieces.worthTrying("https://v.example/film.mp4", emptyList()) shouldBe false
        ExtensionPieces.worthTrying("https://v.example/film.mp4#.m3u8", emptyList()) shouldBe false
        ExtensionPieces.worthTrying("/storage/p.m3u8", emptyList()) shouldBe false
        ExtensionPieces.worthTrying("https://v.example/p.m3u8", listOf("demuxer-lavf-format" to "hls")) shouldBe false
    }

    @Test
    fun `the video's bitrate choice is followed`() {
        ExtensionPieces.bitrate(emptyList()) shouldBe null
        ExtensionPieces.bitrate(listOf("hls-bitrate" to "max")) shouldBe null
        ExtensionPieces.bitrate(listOf("hls-bitrate" to "min")) shouldBe 0L
        ExtensionPieces.bitrate(listOf("hls-bitrate" to "2000000")) shouldBe 2_000_000L
    }

    @Test
    fun `only a plain playlist is used`() {
        ExtensionPieces.playlist(response(media)) shouldBe media
        ExtensionPieces.playlist(response(media, code = 403)) shouldBe null
        ExtensionPieces.playlist(response(media, cookie = "a=b")) shouldBe null
        ExtensionPieces.playlist(response("<html></html>")) shouldBe null
        ExtensionPieces.playlist(response("")) shouldBe null
        ExtensionPieces.playlist(response("#EXTM3U\n" + "#".repeat(5 * 1024 * 1024))) shouldBe null
    }

    @Test
    fun `a stream with subtitles of its own is left to the player when asked`() {
        val master = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="s",NAME="English",URI="s.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=800,SUBTITLES="s"
            p.m3u8
        """.trimIndent()
        val fetch = { url: String -> if (url.endsWith("/m.m3u8")) master else media }
        PiecedHls.build("https://v.example/m.m3u8", keepSubtitles = true, fetch = fetch) shouldBe null
        PiecedHls.build("https://v.example/m.m3u8", fetch = fetch)!!.startsWith("edl://") shouldBe true
    }

    @Test
    fun `pieces are next to where a redirect led`() {
        val list = PiecedHls.build("https://v.example/p.m3u8", baseOf = { "https://cdn.example/x/p.m3u8" }) { media }!!
        list.contains("https://cdn.example/x/a.m4s") shouldBe true
        list.contains("https://cdn.example/x/i.mp4") shouldBe true
    }
}
// <-- KANSHO
