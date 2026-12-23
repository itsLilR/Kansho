package dev.lilrajoo.kansho.tmdb

import kotlinx.serialization.json.Json

// KANSHO -->
object TmdbParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun yearOf(date: String?): Int? = date?.take(4)?.toIntOrNull()

    /** [fallback] is used when the endpoint (search/movie, search/tv) doesn't say the type per item. */
    fun parseSearch(body: String, fallback: MediaType? = null): List<TmdbHit> =
        json.decodeFromString<SearchResponse>(body).results.mapNotNull { item ->
            val type = when (item.mediaType) {
                "movie" -> MediaType.Movie
                "tv" -> MediaType.Tv
                null -> fallback
                else -> null // person results from search/multi
            } ?: return@mapNotNull null
            val title = (if (type == MediaType.Movie) item.title else item.name) ?: item.title ?: item.name
                ?: return@mapNotNull null
            TmdbHit(
                id = item.id,
                type = type,
                title = title,
                originalTitle = item.originalTitle ?: item.originalName,
                year = yearOf(item.releaseDate ?: item.firstAirDate),
                overview = item.overview?.takeIf { it.isNotBlank() },
                posterPath = item.posterPath,
                popularity = item.popularity,
                genreIds = item.genreIds,
                originalLanguage = item.originalLanguage,
            )
        }

    fun parseDetails(body: String, type: MediaType): TmdbDetails {
        val d = json.decodeFromString<DetailsResponse>(body)
        return TmdbDetails(
            id = d.id,
            type = type,
            title = d.title ?: d.name.orEmpty(),
            year = yearOf(d.releaseDate ?: d.firstAirDate),
            overview = d.overview?.takeIf { it.isNotBlank() },
            tagline = d.tagline?.takeIf { it.isNotBlank() },
            genres = d.genres.map { it.name },
            rating = d.voteAverage.takeIf { d.voteCount > 0 },
            voteCount = d.voteCount,
            posterPath = d.posterPath,
            backdropPath = d.backdropPath,
            cast = d.credits?.cast.orEmpty().take(12).map { TmdbCast(it.name, it.character?.takeIf(String::isNotBlank)) },
            originCountry = d.originCountry.ifEmpty { d.productionCountries.map { it.code } },
            seasons = d.seasons.map { TmdbSeason(it.seasonNumber, it.name, it.airDate, emptyList()) },
        )
    }

    fun parseGenres(body: String): List<TmdbGenre> =
        json.decodeFromString<GenreListResponse>(body).genres.map { TmdbGenre(it.id, it.name) }

    fun parseSeason(body: String): TmdbSeason {
        val s = json.decodeFromString<SeasonItem>(body)
        return TmdbSeason(s.seasonNumber, s.name, s.airDate, s.episodes.map { TmdbEpisode(it.episodeNumber, it.name, it.airDate, it.id) }, s.id)
    }
}
// <-- KANSHO
