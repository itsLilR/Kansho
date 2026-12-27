// KANSHO -->
package dev.lilrajoo.kansho.player

import dev.lilrajoo.kansho.browser.PiecedHls
import okhttp3.CookieJar
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit

/**
 * [PiecedHls] for videos from extensions and website sources. Nothing says what kind of stream these are, and they
 * were played by the address until now, so anything doubtful is left to the player.
 */
object ExtensionPieces {
    private const val MAX_BYTES = 4L * 1024 * 1024
    private const val CALL_SECONDS = 5L
    private const val TOTAL_MILLIS = 8_000L

    /** Only addresses that name an HLS playlist, so that other videos don't wait for a request. */
    fun worthTrying(url: String, mpvArgs: List<Pair<String, String>>): Boolean =
        (url.startsWith("http://", true) || url.startsWith("https://", true)) &&
            url.substringBefore('#').contains(".m3u8", true) &&
            // The extension says how the video has to be read.
            mpvArgs.none { it.first == "demuxer" || it.first == "demuxer-lavf-format" }

    /** The video's own `hls-bitrate` as [PiecedHls.build] takes it; null is the player's default, the sharpest. */
    fun bitrate(mpvArgs: List<Pair<String, String>>): Long? {
        val value = mpvArgs.lastOrNull { it.first == "hls-bitrate" }?.second ?: return null
        return if (value == "min") 0L else value.toLongOrNull()
    }

    /**
     * The playlist in [response], or null. A response that isn't a playlist is not read to its end, and one that sets
     * cookies is left to the player, which hands them on to the pieces itself.
     */
    fun playlist(response: Response): String? {
        if (!response.isSuccessful || response.headers("Set-Cookie").isNotEmpty()) return null
        val source = response.body.source()
        if (!source.request(7) || !source.peek().readUtf8(7).startsWith("#EXTM3U")) return null
        if (source.request(MAX_BYTES + 1)) return null
        return source.readUtf8()
    }

    fun build(client: OkHttpClient, url: String, headers: Headers?, mpvArgs: List<Pair<String, String>>): String? {
        // No cookie jar: the player doesn't have it, so what only works with it must not work here either.
        val bare = client.newBuilder()
            .cookieJar(CookieJar.NO_COOKIES)
            .callTimeout(CALL_SECONDS, TimeUnit.SECONDS)
            .build()
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TOTAL_MILLIS)
        val cameFrom = mutableMapOf<String, String>()
        return PiecedHls.build(url, bitrate(mpvArgs), keepSubtitles = true, baseOf = { cameFrom[it] ?: it }) { address ->
            if (System.nanoTime() > deadline) return@build null
            val request = Request.Builder().url(address).apply { headers?.let(::headers) }.build()
            bare.newCall(request).execute().use { response ->
                cameFrom[address] = response.request.url.toString()
                playlist(response)
            }
        }
    }
}
// <-- KANSHO
