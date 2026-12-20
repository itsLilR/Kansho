package dev.lilrajoo.kansho.library

// KANSHO -->
enum class ShowKind(val categoryName: String) {
    Anime("Anime"),
    AnimeMovies("Anime movies"),
    Tv("TV shows"),
    Movies("Movies"),
}

/** [tmdbIsMovie] null = not matched. [originJapan] null = unknown. */
data class CategorizerHints(
    val tmdbIsMovie: Boolean? = null,
    val tmdbGenres: List<String> = emptyList(),
    val originJapan: Boolean? = null,
    val sourceGenres: List<String> = emptyList(),
    val episodeCount: Long = 0,
)

object LibraryCategorizer {
    fun classify(h: CategorizerHints): ShowKind {
        val src = h.sourceGenres.map { it.trim().lowercase() }
        val sourceSaysAnime = src.any { it == "anime" }
        val isAnime = if (h.tmdbIsMovie != null) {
            val animation = h.tmdbGenres.any { it.equals("Animation", ignoreCase = true) }
            // Animation from Japan is anime; unknown origin falls back to the source's own hint.
            animation && (h.originJapan == true || (h.originJapan == null && sourceSaysAnime))
        } else {
            sourceSaysAnime
        }
        val isMovie = h.tmdbIsMovie
            ?: (src.any { it == "movie" || it == "movies" || it == "film" } || h.episodeCount == 1L)
        return when {
            isAnime && isMovie -> ShowKind.AnimeMovies
            isAnime -> ShowKind.Anime
            isMovie -> ShowKind.Movies
            else -> ShowKind.Tv
        }
    }

    /** null when TMDB lists no origin country. */
    fun originJapan(countries: List<String>): Boolean? =
        if (countries.isEmpty()) null else countries.any { it.equals("JP", ignoreCase = true) }

    /** The category the earlier three-way categoriser would have used (for the one-time re-sort). */
    fun legacy(kind: ShowKind): ShowKind = if (kind == ShowKind.AnimeMovies) ShowKind.Anime else kind
}
// <-- KANSHO
