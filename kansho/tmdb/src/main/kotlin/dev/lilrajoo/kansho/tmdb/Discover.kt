package dev.lilrajoo.kansho.tmdb

import java.time.LocalDate

// KANSHO -->
enum class FilterType { All, Tv, Movies, Anime }

enum class DiscoverRow { Trending, Popular, TopRated, Airing, Upcoming }

/**
 * TMDB only trends by day or week; month and year fall back to the most popular releases of that span
 * ([popular] is the matching Popular window).
 */
enum class TrendingWindow(val path: String?, val popular: PopularWindow? = null) {
    Day("day"),
    Week("week"),
    Month(null, PopularWindow.Month),
    Year(null, PopularWindow.Year),
}

/** How far back "Popular" looks, by release / first-air date. */
enum class PopularWindow(val days: Long?) { Week(7), Month(30), Year(365), AllTime(null) }

/** What the Discover filter chips have set. Genres are kept by name, since TV and movie ids differ. */
data class DiscoverFilters(
    val type: FilterType = FilterType.All,
    val genres: Set<String> = emptySet(),
    val trending: TrendingWindow = TrendingWindow.Week,
    val popular: PopularWindow = PopularWindow.AllTime,
) {
    val isDefault: Boolean get() = this == DiscoverFilters()

    fun encode(): String = listOf(type.name, genres.sorted().joinToString(";"), trending.name, popular.name).joinToString("|")

    companion object {
        /** Tolerates anything: unknown or damaged text gives the defaults. */
        fun decode(raw: String): DiscoverFilters {
            val p = raw.split('|')
            if (p.size != 4) return DiscoverFilters()
            return DiscoverFilters(
                type = FilterType.entries.firstOrNull { it.name == p[0] } ?: FilterType.All,
                genres = p[1].split(';').filter { it.isNotBlank() }.toSet(),
                trending = TrendingWindow.entries.firstOrNull { it.name == p[2] } ?: TrendingWindow.Week,
                popular = PopularWindow.entries.firstOrNull { it.name == p[3] } ?: PopularWindow.AllTime,
            )
        }
    }
}

/** TMDB's two genre lists. Names differ between them ("Action & Adventure" vs "Action"), so selection is by name. */
data class GenreLists(val tv: List<TmdbGenre> = emptyList(), val movie: List<TmdbGenre> = emptyList()) {
    /** Every genre name offered, one entry each. */
    fun names(): List<String> = (tv + movie).map { it.name }.distinctBy { it.lowercase() }.sorted()

    /** The ids for [selected] in one list, or null when some selected genre has no counterpart there. */
    fun idsFor(selected: Set<String>, type: MediaType): Set<Int>? {
        val list = if (type == MediaType.Tv) tv else movie
        val ids = selected.map { name -> idFor(name, list) ?: return null }
        return ids.toSet()
    }

    private fun idFor(name: String, list: List<TmdbGenre>): Int? =
        list.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
            ?: list.firstOrNull { parts(it.name).intersect(parts(name)).isNotEmpty() }?.id

    private fun parts(n: String) = n.lowercase().replace("sci-fi", "science fiction").split('&')
        .map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}

/** One TMDB list call. [type] is what its results are when the endpoint doesn't say per item. */
data class DiscoverRequest(val path: String, val params: Map<String, String>, val type: MediaType)

/**
 * A request plus the filtering TMDB can't do for that endpoint. [clientGenres] maps a media type to the
 * genre ids a hit of that type must all have; empty means no genre filtering, and a type missing from a
 * non-empty map is excluded. [clientLanguage] is a required original language.
 */
data class PlanItem(
    val request: DiscoverRequest,
    val clientGenres: Map<MediaType, Set<Int>> = emptyMap(),
    val clientLanguage: String? = null,
) {
    val needsClientFilter: Boolean get() = clientGenres.isNotEmpty() || clientLanguage != null

    fun accepts(hit: TmdbHit): Boolean {
        if (clientLanguage != null && hit.originalLanguage != clientLanguage) return false
        if (clientGenres.isEmpty()) return true
        val wanted = clientGenres[hit.type] ?: return false
        return hit.genreIds.containsAll(wanted)
    }
}

object DiscoverPlans {
    private const val ANIMATION = 16

    fun plan(row: DiscoverRow, f: DiscoverFilters, genres: GenreLists, today: LocalDate): List<PlanItem> {
        val span = f.trending.popular
        if (row == DiscoverRow.Trending && span != null) return plan(DiscoverRow.Popular, f.copy(popular = span), genres, today)
        return planFor(row, f, genres, today)
    }

    private fun planFor(row: DiscoverRow, f: DiscoverFilters, genres: GenreLists, today: LocalDate): List<PlanItem> = when (f.type) {
        FilterType.Anime -> listOf(anime(row, f, genres, today))
        FilterType.Tv -> listOfNotNull(forType(row, MediaType.Tv, f, genres, today))
        FilterType.Movies -> listOfNotNull(forType(row, MediaType.Movie, f, genres, today))
        FilterType.All ->
            if (row == DiscoverRow.Trending) {
                listOfNotNull(trendingAll(f, genres))
            } else {
                listOfNotNull(
                    forType(row, MediaType.Tv, f, genres, today),
                    forType(row, MediaType.Movie, f, genres, today),
                )
            }
    }

    /** The "Airing this week" row is "In cinemas" for movies. */
    fun isCinemas(type: FilterType, row: DiscoverRow) = type == FilterType.Movies && row == DiscoverRow.Airing

    /** Null when a chosen genre exists for neither type. */
    private fun trendingAll(f: DiscoverFilters, genres: GenreLists): PlanItem? {
        val perType = buildMap {
            MediaType.entries.forEach { t -> genres.idsFor(f.genres, t)?.let { put(t, it) } }
        }
        if (f.genres.isNotEmpty() && perType.isEmpty()) return null
        return PlanItem(
            DiscoverRequest("trending/all/${f.trending.path}", emptyMap(), MediaType.Tv),
            clientGenres = if (f.genres.isEmpty()) emptyMap() else perType,
        )
    }

    /** Null when a chosen genre doesn't exist for this type, so that type contributes nothing. */
    private fun forType(row: DiscoverRow, type: MediaType, f: DiscoverFilters, genres: GenreLists, today: LocalDate): PlanItem? {
        val ids = genres.idsFor(f.genres, type) ?: return null
        val tv = type == MediaType.Tv
        val d = today.toString()
        val client = if (ids.isEmpty()) emptyMap() else mapOf(type to ids)
        val withGenres = if (ids.isEmpty()) emptyMap() else mapOf("with_genres" to ids.sorted().joinToString(","))
        return when (row) {
            DiscoverRow.Trending -> PlanItem(
                DiscoverRequest("trending/${type.path}/${f.trending.path}", emptyMap(), type),
                client,
            )
            DiscoverRow.Popular -> {
                val dateKey = if (tv) "first_air_date" else "primary_release_date"
                val window = f.popular.days?.let {
                    mapOf("$dateKey.gte" to today.minusDays(it).toString(), "$dateKey.lte" to d)
                }.orEmpty()
                PlanItem(
                    DiscoverRequest("discover/${type.path}", mapOf("sort_by" to "popularity.desc") + window + withGenres, type),
                )
            }
            DiscoverRow.TopRated -> PlanItem(DiscoverRequest("${type.path}/top_rated", emptyMap(), type), client)
            DiscoverRow.Airing -> PlanItem(
                DiscoverRequest(if (tv) "tv/on_the_air" else "movie/now_playing", emptyMap(), type),
                client,
            )
            DiscoverRow.Upcoming ->
                if (tv) {
                    PlanItem(
                        DiscoverRequest("discover/tv", mapOf("first_air_date.gte" to d, "sort_by" to "popularity.desc") + withGenres, type),
                    )
                } else {
                    PlanItem(DiscoverRequest("movie/upcoming", emptyMap(), type), client)
                }
        }
    }

    /** Anime is TMDB Animation (genre 16) originally in Japanese. */
    private fun anime(row: DiscoverRow, f: DiscoverFilters, genres: GenreLists, today: LocalDate): PlanItem {
        val ids = (genres.idsFor(f.genres, MediaType.Tv) ?: emptySet()) + ANIMATION
        val d = today.toString()
        val week = today.plusDays(7).toString()
        val base = mapOf("with_genres" to ids.sorted().joinToString(","), "with_original_language" to "ja")
        if (row == DiscoverRow.Trending) {
            return PlanItem(
                DiscoverRequest("trending/tv/${f.trending.path}", emptyMap(), MediaType.Tv),
                clientGenres = mapOf(MediaType.Tv to ids),
                clientLanguage = "ja",
            )
        }
        val extra = when (row) {
            DiscoverRow.Popular -> mapOf("sort_by" to "popularity.desc") + (
                f.popular.days?.let {
                    mapOf("first_air_date.gte" to today.minusDays(it).toString(), "first_air_date.lte" to d)
                }.orEmpty()
                )
            DiscoverRow.TopRated -> mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "200")
            DiscoverRow.Airing -> mapOf("sort_by" to "popularity.desc", "air_date.gte" to d, "air_date.lte" to week)
            else -> mapOf("sort_by" to "popularity.desc", "first_air_date.gte" to d)
        }
        return PlanItem(DiscoverRequest("discover/tv", base + extra, MediaType.Tv))
    }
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
