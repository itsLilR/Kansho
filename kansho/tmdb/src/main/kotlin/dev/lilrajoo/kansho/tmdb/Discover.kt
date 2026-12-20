package dev.lilrajoo.kansho.tmdb

import java.time.LocalDate

// KANSHO -->
enum class DiscoverKind { Anime, Tv, Movies }

enum class DiscoverRow { Trending, Popular, TopRated, Airing, Upcoming }

/** One TMDB list call. [type] is what its results are (the list endpoints don't say). */
data class DiscoverRequest(val path: String, val params: Map<String, String>, val type: MediaType)

object DiscoverRows {
    /** Anime is TMDB Animation (genre 16) from Japan, as the library categoriser defines it. */
    fun request(kind: DiscoverKind, row: DiscoverRow, today: LocalDate): DiscoverRequest {
        val d = today.toString()
        val week = today.plusDays(7).toString()
        return when (kind) {
            DiscoverKind.Tv -> when (row) {
                DiscoverRow.Trending -> DiscoverRequest("trending/tv/week", emptyMap(), MediaType.Tv)
                DiscoverRow.Popular -> DiscoverRequest("tv/popular", emptyMap(), MediaType.Tv)
                DiscoverRow.TopRated -> DiscoverRequest("tv/top_rated", emptyMap(), MediaType.Tv)
                DiscoverRow.Airing -> DiscoverRequest("tv/on_the_air", emptyMap(), MediaType.Tv)
                DiscoverRow.Upcoming -> DiscoverRequest(
                    "discover/tv",
                    mapOf("first_air_date.gte" to d, "sort_by" to "popularity.desc"),
                    MediaType.Tv,
                )
            }
            DiscoverKind.Movies -> when (row) {
                DiscoverRow.Trending -> DiscoverRequest("trending/movie/week", emptyMap(), MediaType.Movie)
                DiscoverRow.Popular -> DiscoverRequest("movie/popular", emptyMap(), MediaType.Movie)
                DiscoverRow.TopRated -> DiscoverRequest("movie/top_rated", emptyMap(), MediaType.Movie)
                DiscoverRow.Airing -> DiscoverRequest("movie/now_playing", emptyMap(), MediaType.Movie)
                DiscoverRow.Upcoming -> DiscoverRequest("movie/upcoming", emptyMap(), MediaType.Movie)
            }
            DiscoverKind.Anime -> {
                val base = mapOf("with_genres" to "16", "with_origin_country" to "JP")
                val extra = when (row) {
                    DiscoverRow.Trending -> mapOf("sort_by" to "popularity.desc", "air_date.gte" to today.minusDays(60).toString())
                    DiscoverRow.Popular -> mapOf("sort_by" to "vote_count.desc")
                    DiscoverRow.TopRated -> mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "200")
                    DiscoverRow.Airing -> mapOf("sort_by" to "popularity.desc", "air_date.gte" to d, "air_date.lte" to week)
                    DiscoverRow.Upcoming -> mapOf("sort_by" to "popularity.desc", "first_air_date.gte" to d)
                }
                DiscoverRequest("discover/tv", base + extra, MediaType.Tv)
            }
        }
    }

    /** The "Airing this week" row is "In cinemas" for movies. */
    fun isCinemas(kind: DiscoverKind, row: DiscoverRow) = kind == DiscoverKind.Movies && row == DiscoverRow.Airing
}

/** Normalised title + year, for merging the same show found in several places. */
object TitleKey {
    private val noise = Regex("[^\\p{L}\\p{N}]+")
    private val trailingYear = Regex("\\s*[(\\[]?(19|20)\\d{2}[)\\]]?\\s*$")

    fun normalise(title: String): String =
        title.lowercase().replace(trailingYear, "").replace(noise, " ").trim()

    fun of(title: String, year: Int?): String = normalise(title) + (year?.let { "#$it" } ?: "")

    /**
     * Keeps the first of each duplicate. Two items match when titles match and the years agree
     * (an unknown year matches any).
     */
    fun <T> merge(items: List<T>, title: (T) -> String, year: (T) -> Int?): List<Pair<T, List<T>>> {
        val out = LinkedHashMap<String, MutableList<T>>()
        val years = HashMap<String, Int?>()
        for (item in items) {
            val n = normalise(title(item))
            if (n.isEmpty()) continue
            val y = year(item)
            val match = out.keys.firstOrNull { k ->
                k.substringBefore('#') == n && (y == null || years[k] == null || years[k] == y)
            }
            if (match == null) {
                val k = n + "#" + (out.size)
                out[k] = mutableListOf(item)
                years[k] = y
            } else {
                out.getValue(match).add(item)
                if (years[match] == null) years[match] = y
            }
        }
        return out.values.map { it.first() to it.drop(1) }
    }
}
// <-- KANSHO
