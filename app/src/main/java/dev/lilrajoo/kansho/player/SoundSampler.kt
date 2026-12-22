package dev.lilrajoo.kansho.player

import android.content.Context
import androidx.core.net.toUri
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import dev.lilrajoo.kansho.browser.StreamRanking
import eu.kanade.tachiyomi.util.system.connectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

// KANSHO -->
/** Reads a few minutes of a video's sound, apart from the player, for [SubtitleSync]. */
class SoundSampler(private val context: Context, private val client: OkHttpClient) {
    /** Something the sound can be read from. */
    data class Source(val address: String, val headers: Map<String, String>, val playlist: Boolean)

    /**
     * The cheapest place to read the sound of [url] from, or null when it would use too much data: a stream's sound or
     * smallest quality, but a plain file has to be read with its picture.
     */
    suspend fun source(url: String, headers: Headers?, fileBytes: Long?, seconds: Double): Source? {
        if (!url.startsWith("http")) {
            return when {
                url.startsWith("content://") -> Source(url, emptyMap(), false)
                url.startsWith("file://") || url.startsWith("/") -> Source(url.removePrefix("file://"), emptyMap(), false)
                else -> null
            }
        }
        // Asking for a part is up to the reader: a part copied from the page would be all it ever gets.
        val all = headers?.toMultimap()?.filterKeys { it.lowercase() !in OWN_HEADERS }?.mapValues { it.value.first() }.orEmpty()
        val playlist = runInterruptible(Dispatchers.IO) { playlist(url, headers) }
        if (playlist != null) {
            val smallest = playlist.audio.firstOrNull() ?: playlist.variants.minByOrNull { it.bandwidth }?.url ?: url
            return Source(smallest, all, true)
        }
        val window = (fileBytes ?: return null) / seconds * SubtitleSync.WINDOW_SECONDS
        return Source(url, all, false).takeIf { !metered && window <= MAX_BYTES }
    }

    val metered: Boolean get() = context.connectivityManager.isActiveNetworkMetered

    private fun playlist(url: String, headers: Headers?) = runCatching {
        val request = Request.Builder().url(url).apply { headers?.let(::headers) }.build()
        client.newCall(request).execute().use { r ->
            // A video file is left alone after its first bytes.
            val text = r.isSuccessful && r.peekBody(PLAYLIST_START.length + 3L).string().trimStart('\uFEFF').startsWith(PLAYLIST_START)
            if (text) StreamRanking.parseHls(r.peekBody(PLAYLIST_BYTES).string(), r.request.url.toString()) else null
        }
    }.getOrNull()

    /** Loudness of the sound from [start] seconds on, or null when it can't be read. */
    suspend fun loudness(source: Source, start: Double): FloatArray? {
        val file = File.createTempFile("sound", ".pcm", context.cacheDir)
        file.delete() // made by FFmpeg, which is told never to write over it
        try {
            // Good for opening the file once, so asked for each time.
            val address = if (source.address.startsWith("content://")) {
                FFmpegKitConfig.getSafParameterForRead(context, source.address.toUri())
            } else {
                source.address
            }
            val arguments = buildList {
                addAll(listOf("-v", "info", "-n"))
                if (source.headers.isNotEmpty()) {
                    addAll(listOf("-headers", source.headers.entries.joinToString("") { "${it.key}: ${it.value}\r\n" }))
                }
                // Playlists often give their pieces a made-up file type.
                if (source.playlist) addAll(listOf("-allowed_extensions", "ALL"))
                addAll(listOf("-ss", start.toString(), "-i", address, "-t", "${SubtitleSync.WINDOW_SECONDS}"))
                addAll(listOf("-map", "0:a:0", "-vn", "-sn", "-ac", "1", "-ar", "${SubtitleSync.SAMPLE_RATE}"))
                addAll(listOf("-af", "highpass=f=250,lowpass=f=3400", "-f", "s16le", file.absolutePath))
            }
            val began = System.currentTimeMillis()
            // FFmpeg has been seen running the same command again and again instead of returning: its second greeting then
            // means that the first run is over.
            val greetings = AtomicInteger()
            val done = withTimeoutOrNull(TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val session = FFmpegKit.executeWithArgumentsAsync(
                        arguments.toTypedArray(),
                        {
                            val ok = it.returnCode?.isValueSuccess == true
                            if (!ok && greetings.get() < 2) {
                                logcat(LogPriority.WARN) { "Sound: " + it.allLogsAsString.orEmpty().replace(ADDRESS, "<address>").takeLast(400) }
                            }
                            if (continuation.isActive) continuation.resume(ok)
                        },
                        { log ->
                            if (log.message.orEmpty().startsWith("ffmpeg version") && greetings.incrementAndGet() == 2) {
                                FFmpegKit.cancel(log.sessionId)
                                if (continuation.isActive) continuation.resume(file.length() > 0)
                            }
                        },
                        null,
                    )
                    continuation.invokeOnCancellation { session.cancel() }
                }
            }
            // A slow server may not have sent all of it, but most is still enough to go by.
            val enough = done == true || file.length() >= ENOUGH_SECONDS * SubtitleSync.SAMPLE_RATE * 2L
            logcat(LogPriority.INFO) {
                "Sound from ${start.toInt()} s: ${file.length() / 2 / SubtitleSync.SAMPLE_RATE} s read in ${(System.currentTimeMillis() - began) / 1000} s, finished=$done"
            }
            return if (enough) runInterruptible(Dispatchers.IO) { SubtitleSync.loudness(file.readBytes()) } else null
        } finally {
            file.delete()
        }
    }

    private companion object {
        const val PLAYLIST_START = "#EXTM3U"
        const val PLAYLIST_BYTES = 2L * 1024 * 1024
        const val MAX_BYTES = 80.0 * 1024 * 1024
        const val ENOUGH_SECONDS = 180
        const val TIMEOUT_MS = 120_000L
        val ADDRESS = Regex("""\w+://\S+""")
        val OWN_HEADERS = setOf("range", "if-range", "host", "connection", "accept-encoding", "content-length")
    }
}
// <-- KANSHO
