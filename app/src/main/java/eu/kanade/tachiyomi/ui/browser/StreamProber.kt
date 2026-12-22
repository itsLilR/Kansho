package eu.kanade.tachiyomi.ui.browser

import dev.lilrajoo.kansho.browser.CapturedMedia
import dev.lilrajoo.kansho.browser.HlsPlaylist
import dev.lilrajoo.kansho.browser.MediaStreams
import dev.lilrajoo.kansho.browser.StreamFacts
import dev.lilrajoo.kansho.browser.StreamRanking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

// KANSHO -->
/** Looks at each captured stream, with the page's own headers, to find the actual video among ads and previews. */
class StreamProber(client: OkHttpClient) {
    private val client = client.newBuilder().callTimeout(CALL_SECONDS, TimeUnit.SECONDS).build()

    /** [keepOrder]: the user picked the first one, so only look inside the streams. */
    suspend fun rank(streams: List<CapturedMedia>, keepOrder: Boolean = false): List<Pair<CapturedMedia, StreamFacts>> = coroutineScope {
        val newest = if (keepOrder) streams else streams.sortedByDescending { it.capturedAt }
        val probed = newest.take(MAX_PROBED).map { m ->
            async(Dispatchers.IO) {
                m to (withTimeoutOrNull(TOTAL_MS) { runInterruptible { runCatching { probe(m) }.getOrNull() } } ?: StreamFacts(false))
            }
        }.awaitAll()
        (if (keepOrder) probed else StreamRanking.order(probed)) + newest.drop(MAX_PROBED).map { it to StreamFacts(false) }
    }

    private fun probe(m: CapturedMedia): StreamFacts = when (kindOf(m)) {
        "hls" -> hls(m)
        "dash" -> text(m, m.url)?.let(StreamRanking::parseDash) ?: StreamFacts(false)
        else -> file(m)
    }

    private fun hls(m: CapturedMedia): StreamFacts {
        val first = playlist(m, m.url) ?: return StreamFacts(false)
        // A master only lists the qualities; the length is in each quality's own playlist. The smallest one will do.
        val variant = first.variants.minByOrNull { it.bandwidth } ?: return StreamFacts(true, first.seconds, StreamRanking.heightInUrl(m.url))
        return StreamFacts(
            true,
            playlist(m, variant.url)?.seconds,
            first.variants.mapNotNull { it.height }.maxOrNull(),
            first.qualities(),
            first.subtitles,
        )
    }

    private fun playlist(m: CapturedMedia, url: String): HlsPlaylist? = text(m, url)?.let { StreamRanking.parseHls(it, url) }

    private fun text(m: CapturedMedia, url: String): String? = client.newCall(request(m, url).build()).execute().use { r ->
        if (!r.isSuccessful) return null
        r.peekBody(MAX_PLAYLIST_BYTES).string()
    }

    private fun file(m: CapturedMedia): StreamFacts =
        client.newCall(request(m, m.url).header("Range", "bytes=0-1").build()).execute().use { r ->
            if (!r.isSuccessful) return StreamFacts(false)
            val size = r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                ?: r.header("Content-Length")?.toLongOrNull()?.takeIf { r.code == 200 }
            StreamFacts(true, size?.let(StreamRanking::secondsForSize), StreamRanking.heightInUrl(m.url))
        }

    private fun request(m: CapturedMedia, url: String) = Request.Builder().url(url).headers(
        Headers.Builder().apply { m.headers.forEach { (k, v) -> runCatching { add(k, v) } } }.build(),
    )

    companion object {
        private const val CALL_SECONDS = 4L
        private const val TOTAL_MS = 6_000L
        private const val MAX_PROBED = 10
        private const val MAX_PLAYLIST_BYTES = 3L * 1024 * 1024

        fun kindOf(m: CapturedMedia): String = m.kind.ifBlank {
            val key = MediaStreams.key(m.url)
            when {
                key.endsWith(".m3u8", true) -> "hls"
                key.endsWith(".mpd", true) -> "dash"
                else -> "file"
            }
        }
    }
}
// <-- KANSHO
