package dev.lilrajoo.kansho.player

import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Says when a video has waited at one position for [limit] checks in a row. */
class StallTimer(private val limit: Int) {
    private var waited = 0
    private var at: Int? = null

    fun tick(waiting: Boolean, position: Int?): Boolean {
        waited = if (!waiting) {
            0
        } else if (position == at) {
            waited + 1
        } else {
            1
        }
        at = position
        return waited == limit
    }
}

/**
 * Some extension and website streams spin forever after a jump. Only when one has stopped like that is its playlist
 * read and, if it can be listed piece by piece (see [ExtensionPieces]), the video loaded again from the same place.
 * Videos that play are left alone.
 */
class StallRescue(private val host: PlayerHost, private val page: PagePlayback) {
    private var job: Job? = null

    /** Addresses already tried, so that a video is read and reloaded at most once. */
    private val tried = mutableSetOf<String>()

    fun watch(video: Video) {
        job?.cancel()
        // Browser videos are listed piece by piece from the start.
        if (host.standalone.value != null || video.videoUrl in tried) return
        if (!ExtensionPieces.worthTrying(video.videoUrl, video.mpvArgs)) return
        job = host.scope.launch {
            val timer = StallTimer(CHECKS)
            while (true) {
                delay(CHECK_MILLIS)
                if (timer.tick(isWaiting(), host.pos)) break
            }
            rescue(video)
        }
    }

    /** The same signs that put the spinner on screen, plus a jump that has not finished. */
    private fun isWaiting(): Boolean {
        if (host.isLoadingEpisode.value) return false
        val idle = host.mpv.getPropertyBoolean("core-idle") == true && host.mpv.getPropertyBoolean("pause") == false
        return idle || host.mpv.getPropertyBoolean("seeking") == true ||
            host.mpv.getPropertyBoolean("paused-for-cache") == true
    }

    private suspend fun rescue(video: Video) {
        tried += video.videoUrl
        // The same headers the player was given.
        val headers = video.headers ?: (host.currentSource.value as? HttpSource)?.headers
        val client = Injekt.get<NetworkHelper>().nonCloudflareClient
        val list = withIOContext {
            runCatching { ExtensionPieces.build(client, video.videoUrl, headers, video.mpvArgs) }
                .onFailure { logcat(LogPriority.WARN, it) { "Piece list failed" } }
                .getOrNull()
        }
        logcat(LogPriority.INFO) { "Video stalled; " + if (list == null) "no piece list for it" else "reloading it in pieces" }
        if (list == null || host.currentVideo.value !== video) return
        page.useList(video.videoUrl, list, host.pos?.let { it * 1000L })
        host.reload(video)
    }

    private companion object {
        const val CHECK_MILLIS = 2_000L
        const val CHECKS = 6
    }
}
