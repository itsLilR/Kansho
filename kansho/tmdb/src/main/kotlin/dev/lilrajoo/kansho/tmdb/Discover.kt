package dev.lilrajoo.kansho.tmdb

import java.time.LocalDate

// KANSHO -->
enum class FilterType { All, Tv, Movies, Anime }

/** [Main] is the row the Sort chip controls. */
enum class DiscoverRow { Main, TopRated, Airing, Upcoming }

/** How the main row is ordered. [days] limits it to titles released that recently. */
enum class DiscoverSort(val days: Long? = null) {
    PopularWeek(7),
    PopularMonth(30),
    PopularYear(365),
    PopularAllTime,
    TopRated,
    MostVoted,
    Newest,
    ;

    val isPopular: Boolean get() = this == PopularWeek || this == PopularMonth || this == PopularYear || this == PopularAllTime
}

/** What the Discover filter chips have set. Genres are kept by name, since TV and movie ids differ. */
data class DiscoverFilters(
    val type: FilterType = FilterType.All,
    val genres: Set<String> = emptySet(),
    val sort: DiscoverSort = DiscoverSort.PopularAllTime,
) {
    val isDefault: Boolean get() = this == DiscoverFilters()

    fun encode(): String = listOf(type.name, genres.sorted().joinToString(";"), sort.name).joinToString("|")

    companion object {
        /**
         * Tolerates anything: unknown or damaged text gives the defaults. Up to 1.7.6 this was
         * type|genres|trending|popular, where the last part was Week, Month, Year or AllTime.
         */
        fun decode(raw: String): DiscoverFilters {
            val p = raw.split('|')
            val sort = when (p.size) {
                3 -> p[2]
                4 -> "Popular" + p[3]
                else -> return DiscoverFilters()
            }
            return DiscoverFilters(
                type = FilterType.entries.firstOrNull { it.name == p[0] } ?: FilterType.All,
                genres = p[1].split(';').filter { it.isNotBlank() }.toSet(),
                sort = DiscoverSort.entries.firstOrNull { it.name == sort } ?: DiscoverSort.PopularAllTime,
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

    /** Fewer votes than this and an average says little. */
    private const val MIN_VOTES = "200"

    fun plan(row: DiscoverRow, f: DiscoverFilters, genres: GenreLists, today: LocalDate): List<PlanItem> = when (f.type) {
        FilterType.Anime -> listOf(anime(row, f, genres, today))
        FilterType.Tv -> listOfNotNull(forType(row, MediaType.Tv, f, genres, today))
        FilterType.Movies -> listOfNotNull(forType(row, MediaType.Movie, f, genres, today))
        FilterType.All -> listOfNotNull(
            forType(row, MediaType.Tv, f, genres, today),
            forType(row, MediaType.Movie, f, genres, today),
        )
    }

    /** Rows to show: sorting the main row by rating makes the Top rated row a repeat. */
    fun rows(f: DiscoverFilters): List<DiscoverRow> =
        DiscoverRow.entries.filterNot { it == DiscoverRow.TopRated && f.sort == DiscoverSort.TopRated }

    /** Whether TV and movie results of [row] can be mixed by popularity; other orders are alternated instead. */
    fun mixByPopularity(row: DiscoverRow, f: DiscoverFilters): Boolean = when (row) {
        DiscoverRow.Main -> f.sort.isPopular
        DiscoverRow.TopRated -> false
        else -> true
    }

    /** The "Airing this week" row is "In cinemas" for movies. */
    fun isCinemas(type: FilterType, row: DiscoverRow) = type == FilterType.Movies && row == DiscoverRow.Airing

    private fun sortParams(sort: DiscoverSort, tv: Boolean, today: LocalDate): Map<String, String> {
        val date = if (tv) "first_air_date" else "primary_release_date"
        return when (sort) {
            DiscoverSort.TopRated -> mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to MIN_VOTES)
            DiscoverSort.MostVoted -> mapOf("sort_by" to "vote_count.desc")
            // A few votes keeps out the empty entries TMDB gets every day.
            DiscoverSort.Newest -> mapOf("sort_by" to "$date.desc", "$date.lte" to today.toString(), "vote_count.gte" to "5")
            else -> mapOf("sort_by" to "popularity.desc") + sort.days?.let {
                mapOf("$date.gte" to today.minusDays(it).toString(), "$date.lte" to today.toString())
            }.orEmpty()
        }
    }

    /** Null when a chosen genre doesn't exist for this type, so that type contributes nothing. */
    private fun forType(row: DiscoverRow, type: MediaType, f: DiscoverFilters, genres: GenreLists, today: LocalDate): PlanItem? {
        val ids = genres.idsFor(f.genres, type) ?: return null
        val tv = type == MediaType.Tv
        val d = today.toString()
        val client = if (ids.isEmpty()) emptyMap() else mapOf(type to ids)
        val withGenres = if (ids.isEmpty()) emptyMap() else mapOf("with_genres" to ids.sorted().joinToString(","))
        return when (row) {
            DiscoverRow.Main -> PlanItem(DiscoverRequest("discover/${type.path}", sortParams(f.sort, tv, today) + withGenres, type))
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
        val extra = when (row) {
            DiscoverRow.Main -> sortParams(f.sort, tv = true, today)
            DiscoverRow.TopRated -> sortParams(DiscoverSort.TopRated, tv = true, today)
            DiscoverRow.Airing -> mapOf("sort_by" to "popularity.desc", "air_date.gte" to d, "air_date.lte" to week)
            DiscoverRow.Upcoming -> mapOf("sort_by" to "popularity.desc", "first_air_date.gte" to d)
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
