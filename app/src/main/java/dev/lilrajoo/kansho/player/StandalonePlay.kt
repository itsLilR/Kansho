package dev.lilrajoo.kansho.player

import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.util.lang.Hash
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Headers
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

// KANSHO -->
/** A video from the browser rather than the library: its streams, best first, and the page's subtitle files. */
@Serializable
data class StandalonePlay(
    val title: String,
    val site: String,
    val streams: List<StandaloneStream>,
    val subtitles: List<Track> = emptyList(),
    /** Identifies the page for resuming; null when nothing may be remembered (private tab). */
    val resumeKey: String? = null,
    /** What each subtitle file has to be asked for with. */
    val subtitleHeaders: Map<String, Map<String, String>> = emptyMap(),
    /** Used to guess the show and episode when looking for subtitles online. */
    val pageTitle: String = "",
    val pageUrl: String = "",
) {
    fun encode(): String = Json.encodeToString(this)

    fun videos(): List<Video> = streams.mapIndexed { i, s ->
        Video(
            videoUrl = s.url,
            videoTitle = s.label,
            // Built leniently: one odd value from a page must not stop playback.
            headers = Headers.Builder().apply { s.headers.forEach { (k, v) -> runCatching { add(k, v) } } }.build(),
            preferred = i == 0,
            subtitleTracks = subtitles,
            // mpv starts a playlist without an end marker near its end, as if it were live.
            mpvArgs = buildList {
                if (s.hls) add("demuxer-lavf-o" to "live_start_index=0")
                s.bitrate?.let { add("hls-bitrate" to it.toString()) }
            },
            initialized = true,
        )
    }

    companion object {
        fun decode(raw: String): StandalonePlay? = runCatching { Json.decodeFromString<StandalonePlay>(raw) }.getOrNull()
    }
}

@Serializable
data class StandaloneStream(
    val url: String,
    val headers: Map<String, String>,
    val label: String,
    val hls: Boolean,
    /** Set when this is one quality inside [url]: the player then takes the best one up to this many bits per second. */
    val bitrate: Long? = null,
)

/**
 * Where browser videos were left, so the player can offer to resume. Pages are stored as hashes and the list is app
 * state, so neither the addresses nor the positions end up in backups.
 */
class StandalonePositions(store: PreferenceStore) {
    private val pref = store.getString(Preference.appStateKey("kansho_browser_positions"), "")

    private fun all(): Map<String, Int> =
        runCatching { Json.decodeFromString<Map<String, Int>>(pref.get().ifEmpty { "{}" }) }.getOrDefault(emptyMap())

    fun get(page: String): Int? = all()[key(page)]

    /** Forgets the page when it was barely started or is (almost) finished. */
    @Synchronized
    fun set(page: String, seconds: Int, duration: Int) {
        val map = LinkedHashMap(all())
        val k = key(page)
        map.remove(k) // re-added at the end, so the oldest go first
        if (worthKeeping(seconds, duration)) map[k] = seconds
        pref.set(Json.encodeToString(map.entries.toList().takeLast(MAX).associate { it.key to it.value }))
    }

    private val withoutSubtitles = store.getString(Preference.appStateKey("kansho_browser_subtitles_off"), "")

    private fun pagesWithoutSubtitles() = withoutSubtitles.get().split(',').filter { it.isNotEmpty() }

    fun subtitlesOff(page: String) = key(page) in pagesWithoutSubtitles()

    @Synchronized
    fun setSubtitlesOff(page: String, off: Boolean) {
        val rest = pagesWithoutSubtitles() - key(page)
        withoutSubtitles.set((if (off) rest + key(page) else rest).takeLast(MAX).joinToString(","))
    }

    companion object {
        private const val MAX = 100
        private const val MIN_SECONDS = 60

        fun worthKeeping(seconds: Int, duration: Int) = seconds >= MIN_SECONDS && duration > 0 && seconds < duration * 0.95

        private fun key(page: String) = Hash.md5(page.substringBefore('#')).take(16)
    }
}
// <-- KANSHO
