package dev.lilrajoo.kansho.player

import dev.lilrajoo.kansho.browser.StreamRanking
import eu.kanade.tachiyomi.util.lang.Hash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.Locale

// KANSHO -->
/** What to look for. No [episode] means a movie. */
data class SubtitleQuery(val title: String, val year: Int? = null, val season: Int? = null, val episode: Int? = null) {
    companion object {
        private val IN_TEXT = listOf(
            Regex("""(?i)\bs(\d{1,2})\s*[:.\-·]?\s*e(?:p\.?)?\s*(\d{1,4})\b"""),
            Regex("""(?i)\bseason\s*(\d{1,2})\W{0,4}(?:episode|ep\.?)\s*(\d{1,4})\b"""),
            Regex("""(?i)\b(\d{1,2})x(\d{1,3})\b"""),
        )
        private val EPISODE_IN_TEXT = Regex("""(?i)\b(?:episode|ep)\.?\s*#?(\d{1,4})\b""")
        private val SEASON_IN_TEXT = Regex("""(?i)\bseason\s*(\d{1,2})\b|\b(\d{1,2})(?:st|nd|rd|th)\s+season\b""")
        private val YEAR = Regex("""\(((?:19|20)\d{2})\)""")
        private val IN_URL = listOf(
            Regex("""(?i)/(?:tv|series|shows?|tv-shows?)/\d+(?:-[^/]*)?/(\d{1,2})/(\d{1,4})(?:[/?#]|$)"""),
            Regex("""(?i)season[-_/]?(\d{1,2})[-_/]+(?:episode|ep)[-_/]?(\d{1,4})"""),
            Regex("""(?i)[-_/]s(\d{1,2})[-_]?e(\d{1,4})(?:[-_/?#.]|$)"""),
            Regex("""(?i)[?&](?:s|season)=(\d{1,2}).*?[?&](?:e|ep|episode)=(\d{1,4})"""),
            Regex("""(?i)[-_/](\d{1,2})x(\d{1,3})(?:[-_/?#.]|$)"""),
        )
        private val EPISODE_IN_URL = Regex("""(?i)(?:[-_/]|[?&])(?:episode|ep)[-_/=]?(\d{1,4})(?:[-_/?#&.]|$)""")

        /** Reads the show, season and episode out of a page's (or an episode's) title and address. */
        fun guess(title: String, url: String = "", fallbackTitle: String = title): SubtitleQuery {
            val both = IN_TEXT.firstNotNullOfOrNull { it.find(title) }
            val single = EPISODE_IN_TEXT.find(title)
            val seasonText = SEASON_IN_TEXT.find(title)
            val fromUrl = IN_URL.firstNotNullOfOrNull { it.find(url) }
            // The address is written by a program, so it wins over the page's title.
            val season = (fromUrl ?: both)?.groupValues?.get(1)?.toIntOrNull()
                ?: seasonText?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull()
            val episode = (fromUrl ?: both)?.groupValues?.get(2)?.toIntOrNull()
                ?: (single ?: EPISODE_IN_URL.find(url))?.groupValues?.get(1)?.toIntOrNull()
            val marks = listOfNotNull(both, single, seasonText)
            val first = marks.minByOrNull { it.range.first }
            // "Show S1E2 …" keeps what is before the number, "Episode 2 - Show" what is after it.
            val name = when {
                first == null -> fallbackTitle
                first.range.first > 2 -> title.substring(0, first.range.first)
                else -> title.substring(marks.maxOf { it.range.last } + 1).ifBlank { fallbackTitle }
            }
            val year = YEAR.find(title)?.groupValues?.get(1)?.toIntOrNull()
            val clean = name.replace(YEAR, " ").replace(Regex("""(?i)^\s*watch\s+"""), "").replace(Regex("\\s+"), " ")
                .trim(' ', '-', '–', '—', '|', ':', '·', ',', '(', ')')
            return SubtitleQuery(clean, year, if (episode != null) season ?: 1 else null, episode)
        }
    }
}

/** One subtitle found online. */
data class OnlineSubtitle(val url: String, val lang: String, val name: String) {
    val language: String get() = languageName(lang)

    companion object {
        private val SPECIAL = mapOf("pob" to "pt-BR", "zht" to "zh-Hant", "zhe" to "zh-Hans", "spn" to "es", "spl" to "es-419")

        /** Codes that name the language in English ("ger") rather than in itself ("deu"). */
        private val ENGLISH_CODES = mapOf(
            "alb" to "sq", "arm" to "hy", "baq" to "eu", "bur" to "my", "chi" to "zh", "cze" to "cs", "dut" to "nl",
            "fre" to "fr", "geo" to "ka", "ger" to "de", "gre" to "el", "ice" to "is", "mac" to "mk", "may" to "ms",
            "per" to "fa", "rum" to "ro", "slo" to "sk", "tib" to "bo", "wel" to "cy",
        )
        private val SHORT_CODES by lazy {
            Locale.getISOLanguages().mapNotNull { two ->
                runCatching { Locale.forLanguageTag(two).isO3Language }.getOrNull()?.let { it to two }
            }.toMap()
        }

        /** The two-letter form of a language code, where there is one. */
        fun shortCode(code: String): String = code.lowercase().let { ENGLISH_CODES[it] ?: SHORT_CODES[it] ?: it }

        fun languageName(code: String): String {
            val locale = Locale.forLanguageTag(SPECIAL[code] ?: shortCode(code))
            return (if (code in SPECIAL) locale.displayName else locale.displayLanguage).ifBlank { code }
                .takeUnless { it.equals(code, true) } ?: code.uppercase()
        }

        /** True when both codes, of two or three letters, are the same language. */
        fun isLanguage(code: String, tag: String): Boolean = shortCode(code) == shortCode(tag)
    }
}

/** What was found, for which title, so a wrong guess is visible. [exact] when that title is the very one looked for. */
data class SubtitleResults(val matched: String, val subtitles: List<OnlineSubtitle>, val exact: Boolean = false)

/**
 * Finds subtitles in the free OpenSubtitles catalogue through the public Stremio add-on, which needs no account or key.
 * Nothing is sent until the user searches, and then only the title, season and episode.
 */
class OnlineSubtitles(private val client: OkHttpClient, private val cacheDir: File) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    internal data class Metas(val metas: List<Meta> = emptyList())

    @Serializable
    internal data class Meta(val id: String, val name: String = "", val releaseInfo: String? = null)

    @Serializable
    internal data class Subs(val subtitles: List<Sub> = emptyList())

    @Serializable
    internal data class Sub(val url: String, val lang: String = "", val subtitleFileName: String? = null, val movieReleaseName: String? = null)

    /** Null when no show or movie has that title. */
    suspend fun find(q: SubtitleQuery): SubtitleResults? {
        val type = if (q.episode == null) "movie" else "series"
        // Page titles often end in the name of the site.
        val names = listOf(q.title, q.title.split(SEPARATOR).first().trim()).filter { it.isNotEmpty() }.distinct()
        var meta: Meta? = null
        var exact = false
        for (name in names) {
            val search = "$TITLES/catalog/$type/top".toHttpUrl().newBuilder().addPathSegment("search=$name.json").build()
            val found = pick(json.decodeFromString<Metas>(get(search.toString())).metas, q.copy(title = name)) ?: continue
            exact = norm(found.name) == norm(name) && norm(name).isNotEmpty()
            if (exact || meta == null) meta = found
            if (exact) break
        }
        if (meta == null) return null
        val id = if (q.episode == null) meta.id else "${meta.id}:${q.season ?: 1}:${q.episode}"
        val found = parse(get("$SUBTITLES/subtitles/$type/$id.json"))
        return SubtitleResults(listOfNotNull(meta.name, meta.releaseInfo).joinToString(" · "), found, exact)
    }

    internal fun parse(body: String): List<OnlineSubtitle> = json.decodeFromString<Subs>(body).subtitles
        .map { OnlineSubtitle(it.url, it.lang, it.subtitleFileName ?: it.movieReleaseName.orEmpty()) }
        .distinctBy { it.url }

    internal fun pick(metas: List<Meta>, q: SubtitleQuery): Meta? {
        val usable = metas.filter { it.id.startsWith("tt") }
        val exact = usable.filter { norm(it.name) == norm(q.title) }
        return exact.firstOrNull { q.year != null && it.releaseInfo.orEmpty().startsWith(q.year.toString()) }
            ?: exact.firstOrNull()
            ?: usable.firstOrNull()
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")

    /**
     * Saves a subtitle to a file the player can open. Done here rather than by the player, which would send the video's
     * own headers and cookies along, and can't read subtitles that are cut into pieces.
     */
    suspend fun download(url: String, headers: Map<String, String> = emptyMap()): File {
        val text = get(url, headers).let { body ->
            val playlist = StreamRanking.parseHls(body, url)?.takeIf { it.segments.isNotEmpty() } ?: return@let body
            val gate = Semaphore(6)
            coroutineScope {
                playlist.segments.distinct().take(MAX_SEGMENTS)
                    .map { s -> async { gate.withPermit { get(s, headers) } } }.awaitAll()
            }.let(::joinVtt)
        }
        if (text.trimStart().startsWith("<")) throw IOException("Not a subtitle file")
        val type = when {
            text.trimStart('\uFEFF', ' ', '\r', '\n').startsWith("WEBVTT") -> "vtt"
            text.contains("[Script Info]") -> "ass"
            else -> "srt"
        }
        return runInterruptible(Dispatchers.IO) {
            val dir = File(cacheDir, "subtitles").apply { mkdirs() }
            dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
            File(dir, "${Hash.md5(url)}.$type").apply { writeText(text) }
        }
    }

    private suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url(url).headers(
            Headers.Builder().apply { headers.forEach { (k, v) -> runCatching { add(k, v) } } }.build(),
        ).build()
        client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.peekBody(MAX_BYTES).string()
        }
    }

    companion object {
        private const val TITLES = "https://v3-cinemeta.strem.io"
        private const val SUBTITLES = "https://opensubtitles-v3.strem.io"
        private val SEPARATOR = Regex("""\s+[-–—|•·]\s+|\s*\|\s*""")
        private const val MAX_BYTES = 8L * 1024 * 1024
        private const val MAX_SEGMENTS = 2_000
        private const val KEEP_MS = 24L * 60 * 60 * 1000

        /** Pieces of one WebVTT track as a single file. A line shown across two pieces is in both, so it is kept once. */
        fun joinVtt(parts: List<String>): String {
            val blocks = LinkedHashSet<String>()
            parts.forEach { part ->
                part.replace("\r\n", "\n").trimStart('\uFEFF').split(Regex("\n{2,}")).forEach { raw ->
                    val lines = raw.trim('\n').lines()
                    val at = lines.indexOfFirst { "-->" in it }
                    if (at >= 0) {
                        blocks += lines.drop(at).joinToString("\n")
                    } else if (raw.startsWith("STYLE")) {
                        blocks += raw.trim()
                    }
                }
            }
            return "WEBVTT\n\n" + blocks.joinToString("\n\n") + "\n"
        }
    }
}
// <-- KANSHO
