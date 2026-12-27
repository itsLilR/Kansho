package dev.lilrajoo.kansho.player

import androidx.lifecycle.viewModelScope
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** What a video from the built-in browser needs besides playing: its old position and its piece list. */
class PagePlayback(private val host: PlayerHost) {
    private val standalonePositions: StandalonePositions = Injekt.get()
    private val standalone get() = host.standalone
    private val isLoadingEpisode get() = host.isLoadingEpisode
    private val incognitoMode get() = host.incognitoMode
    private val duration get() = host.duration
    private val viewModelScope get() = host.scope

    /** Forgets the previous video, before another one starts. */
    fun reset() {
        standalonePosition = 0L
        resumeChecked = false
        _resumeOffer.value = null
    }

    fun clearOffer() {
        _resumeOffer.value = null
    }

    private fun seekTo(seconds: Int) = host.seekTo(seconds)

    /** Where the browser video is, in seconds. Zero until it has played, whatever was playing before. */
    @Volatile
    var standalonePosition = 0L
        private set

    private var resumeChecked = false
    private val _resumeOffer = MutableStateFlow<Int?>(null)

    /** Seconds the user can jump to because they watched this page's video before. */
    val resumeOffer = _resumeOffer.asStateFlow()

    private var pieces: Pair<Video, String?>? = null

    /** A list of pieces to play instead of the address, for streams the player can't jump around in. */
    fun piecesFor(video: Video): String? = pieces?.takeIf { it.first === video }?.second

    /** The list for a library video that stalled, see [StallRescue]. */
    private var rescued: Pair<String, String>? = null

    private var reloadAt: Long? = null

    /** [millis] is where the video stalled: the saved position can still be from before the jump. */
    fun useList(url: String, list: String, millis: Long?) {
        rescued = url to list
        reloadAt = millis
    }

    /** Where to start the video being loaded, if it is one that stalled. */
    fun takeReloadPosition(): Long? = reloadAt.also { reloadAt = null }

    suspend fun preparePieces(video: Video) {
        if (standalone.value == null) {
            pieces = video to rescued?.takeIf { it.first == video.videoUrl }?.second
            return
        }
        // Only the browser's HLS streams carry this option, see StandalonePlay.videos().
        if (video.mpvArgs.none { it.first == "demuxer-lavf-o" }) return
        val bitrate = video.mpvArgs.firstOrNull { it.first == "hls-bitrate" }?.second?.toLongOrNull()
        val client = Injekt.get<eu.kanade.tachiyomi.network.NetworkHelper>().client.newBuilder()
            .callTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        val list = withIOContext {
            runCatching {
                dev.lilrajoo.kansho.browser.PiecedHls.build(video.videoUrl, bitrate) { url ->
                    val request = okhttp3.Request.Builder().url(url).apply { video.headers?.let(::headers) }.build()
                    client.newCall(request).execute().use { r -> if (r.isSuccessful) r.body.string() else null }
                }
            }.onFailure { logcat(LogPriority.WARN, it) { "Piece list failed" } }.getOrNull()
        }
        logcat(LogPriority.INFO) { if (list == null) "Piece list not used" else "Piece list: ${list.length} characters" }
        pieces = video to list
    }

    /** Called when a file has loaded: a page watched before starts at 00:00 but offers its old position for a while. */
    fun offerResume() {
        val key = standalone.value?.resumeKey ?: return
        if (resumeChecked) return
        resumeChecked = true
        val seconds = standalonePositions.get(key) ?: return
        _resumeOffer.value = seconds
        viewModelScope.launch {
            kotlinx.coroutines.delay(15_000L)
            _resumeOffer.compareAndSet(seconds, null)
        }
    }

    fun onResumeOffer() {
        val seconds = _resumeOffer.value ?: return
        _resumeOffer.value = null
        seekTo(seconds)
    }

    fun onSecond(play: StandalonePlay, position: Long) {
        if (isLoadingEpisode.value) return
        standalonePosition = position
        host.onPageSecond(position.toInt())
        val key = play.resumeKey ?: return
        // Wait for the offer to go before writing, so looking at the first minute doesn't lose the old position.
        if (position % 5 != 0L || position < 60 || _resumeOffer.value != null || incognitoMode) return
        standalonePositions.set(key, position.toInt(), duration ?: return)
    }
}
