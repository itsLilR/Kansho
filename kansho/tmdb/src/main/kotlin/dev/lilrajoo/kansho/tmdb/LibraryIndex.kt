package dev.lilrajoo.kansho.tmdb

// KANSHO -->
/** What Discover knows about one library entry. [tmdbId]/[type] come from its TMDB link, [year] from its TMDB info. */
data class LibraryEntryInfo(val title: String, val year: Int? = null, val tmdbId: Long? = null, val type: MediaType? = null)

/**
 * Decides whether a TMDB title is already in the library.
 * 1. A library entry linked to the same TMDB id and type is a match.
 * 2. An entry linked to a different TMDB title never matches by name (same name, different show).
 * 3. Otherwise normalised title, then year when both sides have one, then type when both have one.
 */
class LibraryIndex(entries: List<LibraryEntryInfo>) {
    private val linked = entries.filter { it.tmdbId != null }.mapTo(HashSet()) { it.tmdbId to it.type }
    private val byTitle: Map<String, List<LibraryEntryInfo>> =
        entries.filter { it.tmdbId == null }.groupBy { TitleKey.normalise(it.title) }
    private val linkedTitles: Map<String, List<LibraryEntryInfo>> =
        entries.filter { it.tmdbId != null }.groupBy { TitleKey.normalise(it.title) }

    fun contains(hit: TmdbHit): Boolean = matches(hit.id, hit.type, hit.title, hit.year)

    fun matches(id: Long?, type: MediaType?, title: String, year: Int?): Boolean {
        if (id != null && linked.any { (lid, ltype) -> lid == id && (ltype == null || type == null || ltype == type) }) {
            return true
        }
        val key = TitleKey.normalise(title)
        return byTitle[key].orEmpty().any { e ->
            (e.year == null || year == null || e.year == year) &&
                (e.type == null || type == null || e.type == type)
        }
    }

    /** Title-only check for results from sources, which carry no id, year or type. */
    fun containsTitle(title: String): Boolean {
        val key = TitleKey.normalise(title)
        return key in byTitle || key in linkedTitles
    }

    companion object {
        val EMPTY = LibraryIndex(emptyList())
    }
}
// <-- KANSHO
