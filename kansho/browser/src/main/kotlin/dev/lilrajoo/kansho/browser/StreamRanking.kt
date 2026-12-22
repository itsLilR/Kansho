package dev.lilrajoo.kansho.browser

// KANSHO -->
/** What a quick look at a stream told us. [seconds] is an estimate for plain files. */
data class StreamFacts(val reachable: Boolean, val seconds: Double? = null, val height: Int? = null)

/** A parsed HLS playlist: a master lists [variants], a media playlist has a length. */
data class HlsPlaylist(val variants: List<HlsVariant>, val seconds: Double)

data class HlsVariant(val url: String, val bandwidth: Long, val height: Int?)

/** Tells the actual video from the ads, previews and trailers a page also loads. */
object StreamRanking {
    /** Streams at least this close to the longest one count as the same video in another quality or from another server. */
    private const val SAME_VIDEO = 0.75

    /** What a stream whose length can't be read counts as: more than an ad, less than an episode. */
    private const val UNKNOWN_SECONDS = 600.0

    /** Bytes per second of a typical web video, to turn a file size into a rough length. */
    private const val TYPICAL_BYTES_PER_SECOND = 200_000.0

    private val HEIGHT = Regex("""RESOLUTION=\d+x(\d+)""")
    private val BANDWIDTH = Regex("""(?:^|[:,])BANDWIDTH=(\d+)""")
    private val MPD_DURATION = Regex("""mediaPresentationDuration="PT(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?"""")
    private val MPD_HEIGHT = Regex("""\bheight="(\d+)"""")

    fun secondsForSize(bytes: Long): Double = bytes / TYPICAL_BYTES_PER_SECOND

    /** Null when [text] isn't an HLS playlist, e.g. an error page. */
    fun parseHls(text: String, baseUrl: String): HlsPlaylist? {
        if (!text.trimStart('\uFEFF', ' ', '\r', '\n').startsWith("#EXTM3U")) return null
        val variants = ArrayList<HlsVariant>()
        var seconds = 0.0
        var pending: String? = null
        text.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.startsWith("#EXT-X-STREAM-INF") -> pending = line
                line.startsWith("#EXTINF:") -> seconds += line.substringAfter(':').substringBefore(',').trim().toDoubleOrNull() ?: 0.0
                line.isEmpty() || line.startsWith("#") -> Unit
                else -> pending?.let { info ->
                    pending = null
                    val url = runCatching { java.net.URI(baseUrl).resolve(line).toString() }.getOrNull() ?: return@let
                    variants += HlsVariant(
                        url,
                        BANDWIDTH.find(info)?.groupValues?.get(1)?.toLongOrNull() ?: 0L,
                        HEIGHT.find(info)?.groupValues?.get(1)?.toIntOrNull(),
                    )
                }
            }
        }
        return HlsPlaylist(variants, seconds)
    }

    fun parseDash(text: String): StreamFacts {
        if (!text.contains("<MPD")) return StreamFacts(reachable = false)
        val seconds = MPD_DURATION.find(text)?.groupValues?.let { g ->
            (g[1].toDoubleOrNull() ?: 0.0) * 3600 + (g[2].toDoubleOrNull() ?: 0.0) * 60 + (g[3].toDoubleOrNull() ?: 0.0)
        }
        return StreamFacts(true, seconds, MPD_HEIGHT.findAll(text).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull())
    }

    /**
     * Best first: the longest video, and among streams of about that length the sharpest, then the newest. Streams that
     * didn't answer go last instead of being dropped, since the player may still manage.
     */
    fun order(streams: List<Pair<CapturedMedia, StreamFacts>>): List<Pair<CapturedMedia, StreamFacts>> {
        fun length(f: StreamFacts) = if (f.reachable) f.seconds?.takeIf { it > 0 } ?: UNKNOWN_SECONDS else -1.0
        val longest = streams.maxOfOrNull { length(it.second) } ?: return emptyList()
        val (main, rest) = streams.partition { longest > 0 && length(it.second) >= longest * SAME_VIDEO }
        return main.sortedWith(
            compareByDescending<Pair<CapturedMedia, StreamFacts>> { it.second.height ?: 0 }.thenByDescending { it.first.capturedAt },
        ) + rest.sortedWith(
            compareByDescending<Pair<CapturedMedia, StreamFacts>> { length(it.second) }.thenByDescending { it.first.capturedAt },
        )
    }
}

/** Subtitle files a page loaded, minus the ones that aren't subtitles for the whole video. */
object PageSubtitles {
    private val NOT_SUBTITLES = Regex("""(?i)(thumb|sprite|storyboard|preview|seg|chunk|frag)""")
    private val CODE = Regex("""(?i)(?:^|[._\- ])([a-z]{2,3})(?:[-_][a-z]{2,4})?$""")
    private val WORDS = listOf(
        "english" to "en", "spanish" to "es", "french" to "fr", "german" to "de", "italian" to "it", "portuguese" to "pt",
        "japanese" to "ja", "korean" to "ko", "chinese" to "zh", "arabic" to "ar", "hindi" to "hi", "russian" to "ru",
    )

    fun usable(all: List<CapturedMedia>): List<CapturedMedia> {
        val candidates = all.filterNot { NOT_SUBTITLES.containsMatchIn(name(it.url)) }.distinctBy { MediaStreams.key(it.url) }
        // A run of files that differ only in a number is one track cut into pieces, which the stream itself already has.
        val runs = candidates.groupingBy { MediaStreams.key(it.url).replace(Regex("""\d+"""), "#") }.eachCount()
        return candidates.filter { (runs[MediaStreams.key(it.url).replace(Regex("""\d+"""), "#")] ?: 0) < 4 }
    }

    /** The language its file name mentions, or "". */
    fun language(url: String): String {
        val base = name(url).substringBeforeLast('.')
        WORDS.firstOrNull { base.contains(it.first, ignoreCase = true) }?.let { return it.second }
        val code = CODE.find(base)?.groupValues?.get(1)?.lowercase() ?: return ""
        return code.takeIf { it in KNOWN }.orEmpty()
    }

    private fun name(url: String) = MediaStreams.key(url).substringAfterLast('/')

    private val KNOWN: Set<String> by lazy {
        java.util.Locale.getISOLanguages().flatMapTo(HashSet()) { c ->
            listOfNotNull(c, runCatching { java.util.Locale.forLanguageTag(c).isO3Language }.getOrNull())
        }
    }
}
// <-- KANSHO
