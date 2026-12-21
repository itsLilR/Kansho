package dev.lilrajoo.kansho.tmdb

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// KANSHO -->
/** The next unaired episode of a TV show, as TMDB reports it. [airDate] is ISO yyyy-MM-dd. */
data class NextEpisode(val season: Int, val episode: Int, val airDate: String) {
    /** Compact form for the cache table. */
    fun encode() = "$season|$episode|$airDate"

    /** Days from [today] until it airs; null if the date is unreadable or already past. */
    fun daysUntil(today: LocalDate): Int? {
        val date = runCatching { LocalDate.parse(airDate) }.getOrNull() ?: return null
        val days = ChronoUnit.DAYS.between(today, date)
        return if (days < 0) null else days.toInt()
    }

    companion object {
        const val NONE = "none"

        fun decode(raw: String): NextEpisode? {
            val p = raw.split('|')
            if (p.size != 3) return null
            return NextEpisode(p[0].toIntOrNull() ?: return null, p[1].toIntOrNull() ?: return null, p[2])
        }

        private val json = Json { ignoreUnknownKeys = true }

        /** Reads `next_episode_to_air` from a TV details response; null when there isn't one. */
        fun parse(body: String): NextEpisode? {
            val n = json.decodeFromString<NextResponse>(body).next ?: return null
            val date = n.airDate?.takeIf { it.isNotBlank() } ?: return null
            return NextEpisode(n.season, n.episode, date)
        }
    }
}

@Serializable
private data class NextResponse(@SerialName("next_episode_to_air") val next: NextItem? = null)

@Serializable
private data class NextItem(
    @SerialName("season_number") val season: Int,
    @SerialName("episode_number") val episode: Int,
    @SerialName("air_date") val airDate: String? = null,
)
// <-- KANSHO
