package dev.lilrajoo.kansho.websource

// KANSHO -->
enum class FallbackKind { Trending, Popular }

/** Lists of well-known titles from outside the site (TMDB), for sites without their own popular/trending pages. */
interface ListFallback {
    /** False when unavailable (for example no TMDB key), so the filter is hidden. */
    val available: Boolean
    suspend fun titles(kind: FallbackKind, page: Int): List<String>

    /** A poster for [title] when one matches exactly, else null. Used when a site's own images won't load. */
    suspend fun poster(title: String, kind: ShowKind? = null): String? = null

    /** Whether added sites should list English titles only. Extensions aren't affected. */
    val englishOnly: Boolean get() = false

    /** Whether [title] was made in English; null when nothing by that name is known. */
    suspend fun isEnglish(title: String, kind: ShowKind? = null): Boolean? = null

    /** The id of the best known title called exactly this. */
    suspend fun idOf(title: String, kind: ShowKind): Long? = null

    /** What people who liked a title also liked, found by its [id] or else its name. */
    suspend fun similar(title: String, kind: ShowKind?, id: Long?): List<CatalogTitle> = emptyList()

    // For sites that address titles by TMDB id:

    /** The full TV or movie list, in [sort] order and limited to [genre] when given. */
    suspend fun catalog(kind: ShowKind, page: Int, sort: CatalogSort = CatalogSort.Popular, genre: String? = null): CatalogPage? = null

    suspend fun find(query: String): List<CatalogTitle> = emptyList()

    /** What the title with this id is called; empty when there is none. */
    suspend fun namesOf(id: Long, kind: ShowKind): List<String> = emptyList()

    /** Every episode that has aired. */
    suspend fun episodes(id: Long): List<CatalogEpisode> = emptyList()
}

/**
 * Renders a page the way a browser does (JavaScript run), for sites that send an empty shell and build their
 * lists in the page. Returns the rendered HTML, or null if it couldn't.
 */
interface PageRenderer {
    /** [links]: for lists that grow as you scroll, keep scrolling until the page has this many links or stops growing. */
    suspend fun render(url: String, waitFor: String?, links: Int = 0): String?

    /**
     * Where a button of the page leads, for sites whose menu isn't made of links: presses the first one whose text
     * matches the JavaScript pattern [label]. Null when there is none or it doesn't lead to another page.
     */
    suspend fun follow(url: String, label: String): String? = null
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
