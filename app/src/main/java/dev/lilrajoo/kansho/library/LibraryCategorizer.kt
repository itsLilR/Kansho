package dev.lilrajoo.kansho.library

// KANSHO -->
enum class ShowKind(val categoryName: String) {
    Anime("Anime"),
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
        if (h.tmdbIsMovie != null) {
            val animation = h.tmdbGenres.any { it.equals("Animation", ignoreCase = true) }
            // Animation from Japan is anime; unknown origin falls back to the source's own hint.
            if (animation && (h.originJapan == true || (h.originJapan == null && sourceSaysAnime))) return ShowKind.Anime
            return if (h.tmdbIsMovie) ShowKind.Movies else ShowKind.Tv
        }
        if (sourceSaysAnime) return ShowKind.Anime
        if (src.any { it == "movie" || it == "movies" || it == "film" } || h.episodeCount == 1L) return ShowKind.Movies
        return ShowKind.Tv
    }
}
// <-- KANSHO
