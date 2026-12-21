package dev.lilrajoo.kansho.websource

// KANSHO -->
enum class FallbackKind { Trending, Popular }

/** Lists of well-known titles from outside the site (TMDB), for sites without their own popular/trending pages. */
interface ListFallback {
    /** False when unavailable (for example no TMDB key), so the filter is hidden. */
    val available: Boolean
    suspend fun titles(kind: FallbackKind, page: Int): List<String>

    /** A poster for [title] when one matches exactly, else null. Used when a site's own images won't load. */
    suspend fun poster(title: String): String? = null
}

/**
 * Renders a page the way a browser does (JavaScript run), for sites that send an empty shell and build their
 * lists in the page. Returns the rendered HTML, or null if it couldn't.
 */
interface PageRenderer {
    suspend fun render(url: String, waitFor: String?): String?
}

object FallbackMatcher {
    private fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** The site's card for [title]: exact normalised match only, so a wrong show never sneaks in. */
    fun pick(title: String, cards: List<Card>): Card? {
        val t = norm(title)
        if (t.isEmpty()) return null
        return cards.firstOrNull { norm(it.title) == t }
    }
}
// <-- KANSHO
