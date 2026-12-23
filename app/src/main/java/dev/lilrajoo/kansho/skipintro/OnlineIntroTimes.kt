package dev.lilrajoo.kansho.skipintro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

// KANSHO -->
/** Looks up where an episode's recap, intro and credits are in TheIntroDB, a free public catalogue that needs no key. */
class OnlineIntroTimes(private val client: OkHttpClient) {
    @Serializable
    private data class Answer(
        val recap: List<Part> = emptyList(),
        val intro: List<Part> = emptyList(),
        val credits: List<Part> = emptyList(),
        val preview: List<Part> = emptyList(),
    )

    @Serializable
    private data class Part(@SerialName("start_ms") val start: Long? = null, @SerialName("end_ms") val end: Long? = null)

    /** Empty when nothing is known about the episode. */
    suspend fun find(imdbId: String, season: Int, episode: Int, duration: Int): List<SkipWindow> {
        val url = API.toHttpUrl().newBuilder().addQueryParameter("imdb_id", imdbId)
            .addQueryParameter("season", season.toString()).addQueryParameter("episode", episode.toString()).build()
        return runInterruptible(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                parse(r.peekBody(MAX_BYTES).string(), duration)
            }
        }
    }

    companion object {
        private const val API = "https://api.theintrodb.org/v2/media"
        private const val MAX_BYTES = 256L * 1024
        private val json = Json { ignoreUnknownKeys = true }

        /** Times that can't be right for a video of [duration] seconds are left out: they belong to another cut. */
        fun parse(body: String, duration: Int): List<SkipWindow> {
            val answer = json.decodeFromString<Answer>(body)
            fun Part.seconds() = ((start ?: 0) / 1000).toInt() to (end?.let { (it / 1000).toInt() } ?: duration)
            fun early(kind: SkipKind, parts: List<Part>) = parts.filter { it.end != null }.map { it.seconds() }
                .firstOrNull { (s, e) -> e - s >= MIN_SECONDS && e <= duration / 2 }
                ?.let { (s, e) -> SkipWindow(kind, s, e) }
            val credits = answer.credits.filter { it.start != null }.map { it.seconds() }
                .lastOrNull { (s, e) -> s >= duration / 2 && s < duration && e > s }
                ?.let { (s, e) ->
                    // What follows the credits is often only the preview of the next episode.
                    val preview = answer.preview.map { it.seconds() }.firstOrNull { it.first in e - 5..e + 5 }
                    SkipWindow(SkipKind.Outro, s, maxOf(e, preview?.second ?: e).coerceAtMost(duration))
                }
            return listOfNotNull(early(SkipKind.Recap, answer.recap), early(SkipKind.Intro, answer.intro), credits)
        }

        private const val MIN_SECONDS = 5
    }
}
// <-- KANSHO
