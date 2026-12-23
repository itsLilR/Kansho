package dev.lilrajoo.kansho.tmdb

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// KANSHO -->
enum class MediaType(val path: String) { Movie("movie"), Tv("tv") }

/** One search hit, already normalised across movies and TV. */
data class TmdbHit(
    val id: Long,
    val type: MediaType,
    val title: String,
    val originalTitle: String?,
    val year: Int?,
    val overview: String?,
    val posterPath: String?,
    val popularity: Double,
    val genreIds: List<Int> = emptyList(),
    val originalLanguage: String? = null,
)

data class TmdbEpisode(val number: Int, val name: String?, val airDate: String?, val id: Long? = null)

data class TmdbSeason(val number: Int, val name: String?, val airDate: String?, val episodes: List<TmdbEpisode>, val id: Long? = null)

data class TmdbCast(val name: String, val character: String?)

data class TmdbDetails(
    val id: Long,
    val type: MediaType,
    val title: String,
    val year: Int?,
    val overview: String?,
    val tagline: String?,
    val genres: List<String>,
    val rating: Double?,
    val voteCount: Int,
    val posterPath: String?,
    val backdropPath: String?,
    val cast: List<TmdbCast>,
    val originCountry: List<String>,
    /** Season summaries only (TV); episode lists are fetched per season. */
    val seasons: List<TmdbSeason>,
)

object TmdbImages {
    private const val BASE = "https://image.tmdb.org/t/p/"
    fun poster(path: String?) = path?.let { "${BASE}w500$it" }
    fun backdrop(path: String?) = path?.let { "${BASE}w1280$it" }
}

// ---- wire models ----
@Serializable
internal data class SearchResponse(val results: List<SearchItem> = emptyList())

@Serializable
internal data class SearchItem(
    val id: Long,
    @SerialName("media_type") val mediaType: String? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    val popularity: Double = 0.0,
    @SerialName("genre_ids") val genreIds: List<Int> = emptyList(),
    @SerialName("original_language") val originalLanguage: String? = null,
)

@Serializable
internal data class Country(@SerialName("iso_3166_1") val code: String)

@Serializable
internal data class Genre(val name: String)

@Serializable
internal data class CastItem(val name: String, val character: String? = null)

@Serializable
internal data class Credits(val cast: List<CastItem> = emptyList())

@Serializable
internal data class SeasonItem(
    val id: Long? = null,
    @SerialName("season_number") val seasonNumber: Int,
    val name: String? = null,
    @SerialName("air_date") val airDate: String? = null,
    val episodes: List<EpisodeItem> = emptyList(),
)

@Serializable
internal data class EpisodeItem(
    val id: Long? = null,
    @SerialName("episode_number") val episodeNumber: Int,
    val name: String? = null,
    @SerialName("air_date") val airDate: String? = null,
)

@Serializable
internal data class DetailsResponse(
    val id: Long,
    val title: String? = null,
    val name: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val overview: String? = null,
    val tagline: String? = null,
    val genres: List<Genre> = emptyList(),
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val credits: Credits? = null,
    @SerialName("origin_country") val originCountry: List<String> = emptyList(),
    @SerialName("production_countries") val productionCountries: List<Country> = emptyList(),
    val seasons: List<SeasonItem> = emptyList(),
)
// <-- KANSHO

// KANSHO -->
data class TmdbGenre(val id: Int, val name: String)

@Serializable
internal data class GenreItem(val id: Int, val name: String)

@Serializable
internal data class GenreListResponse(val genres: List<GenreItem> = emptyList())
// <-- KANSHO
