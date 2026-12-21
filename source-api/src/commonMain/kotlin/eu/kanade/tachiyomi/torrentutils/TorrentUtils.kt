package eu.kanade.tachiyomi.torrentutils

import eu.kanade.tachiyomi.torrentutils.model.TorrentInfo

// KANSHO -->
/**
 * Kept so extensions that still link against it load. The torrent server is no longer bundled, so
 * torrent links are not supported.
 */
object TorrentUtils {
    @Suppress("UNUSED_PARAMETER")
    fun getTorrentInfo(
        url: String,
        title: String,
    ): TorrentInfo {
        throw UnsupportedOperationException("Torrent links are not supported")
    }
}
// <-- KANSHO
