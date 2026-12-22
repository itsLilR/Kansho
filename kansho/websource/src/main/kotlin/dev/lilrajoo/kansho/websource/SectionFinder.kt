package dev.lilrajoo.kansho.websource

import org.jsoup.nodes.Document
import java.net.URI

// KANSHO -->
/** A site's own "popular" / "latest" / "trending" pages, as absolute URLs. Null where the site has none. */
data class SiteSections(val popular: String? = null, val latest: String? = null, val trending: String? = null)

/** Full list pages for TV shows and movies, as absolute URLs. */
data class KindLists(val tv: String? = null, val movie: String? = null)

/** Finds a site's own popular/latest/trending pages from its links (nav menus, footers) by URL pattern and link text. */
object SectionFinder {
    private val trending = Regex("""(?i)(^|[^a-z])(trending|trend|hot|buzzing)([^a-z]|$)""")
    private val popular = Regex(
        """(?i)(popular|most[-_ ]?(watched|viewed|popular)|top[-_ ]?(rated|movies|series|shows|anime|imdb)|best[-_ ]?(movies|series|shows|anime))|[?&](sort|orderby|order)=(popular|views|view|rating|top)""",
    )
    private val latest = Regex(
        """(?i)(latest|newest|new[-_ ]?(releases?|episodes?|arrivals?|added)|recently[-_ ]?(added|updated|released)|just[-_ ]?added|last[-_ ]?updated)|[?&](sort|orderby|order)=(latest|new|newest|date|updated|recent)""",
    )

    fun find(doc: Document, baseUrl: String? = null): SiteSections {
        val origin = (baseUrl ?: doc.location()).let { hostOf(it) }
        val links = doc.select("a[href]").mapNotNull { a ->
            val href = PageAddress.page(a.absUrl("href"))
            if (href.isEmpty() || !href.startsWith("http")) return@mapNotNull null
            if (origin != null && hostOf(href) != origin) return@mapNotNull null
            val path = PageAddress.path(href) ?: return@mapNotNull null
            if (path.isEmpty() || path == "/") return@mapNotNull null
            Triple(href, path, a.text().trim())
        }
        fun pick(rx: Regex): String? {
            // URL patterns beat link text; short paths are section pages, long ones individual shows.
            fun best(match: (Triple<String, String, String>) -> Boolean) = links.filter(match).minByOrNull { it.second.length }?.first
            return best { rx.containsMatchIn(it.second) }
                ?: best { it.third.length in 3..24 && rx.containsMatchIn(it.third) }
        }
        val t = pick(trending)
        val p = pick(popular)?.takeIf { it != t }
        val l = pick(latest)?.takeIf { it != t && it != p }
        return SiteSections(popular = p, latest = l, trending = t)
    }

    private val tvPath = Regex("""(?i)^(/[^/]+)?/(tv|tv-?shows?|tv-?series|web-?series|series|shows)/?(\?.*)?$""")
    private val moviePath = Regex("""(?i)^(/[^/]+)?/(movies?|films?)/?(\?.*)?$""")
    private val tvText = Regex("""(?i)^(all\s+|browse\s+)?(tv|tv[ -]?shows?|tv[ -]?series|web[ -]?series|series|shows)$""")
    private val movieText = Regex("""(?i)^(all\s+|browse\s+)?(movies?|films?)$""")

    // "/discover/more/popular/movie": the whole list as one of many rows.
    private val tvRow = Regex("""(?i)^(/[^/]+){0,3}/(popular|all)/(tv|tv-?shows?|tv-?series|series|shows)/?$""")
    private val movieRow = Regex("""(?i)^(/[^/]+){0,3}/(popular|all)/(movies?|films?)/?$""")

    /** The site's full TV and movie list pages, from its nav links. */
    fun findKinds(doc: Document, baseUrl: String? = null): KindLists {
        val all = kindCandidates(doc, baseUrl)
        val tv = all.tv.firstOrNull()
        return KindLists(tv, all.movie.firstOrNull { it != tv })
    }

    /** Pages that could be the full lists, best first: a link's name alone doesn't say whether it lists anything. */
    data class Candidates(val tv: List<String> = emptyList(), val movie: List<String> = emptyList())

    fun kindCandidates(doc: Document, baseUrl: String? = null): Candidates {
        val origin = (baseUrl ?: doc.location()).let { hostOf(it) }
        val links = doc.select("a[href]").mapNotNull { a ->
            val href = PageAddress.page(a.absUrl("href"))
            if (!href.startsWith("http") || (origin != null && hostOf(href) != origin)) return@mapNotNull null
            val path = PageAddress.path(href) ?: return@mapNotNull null
            if (path.length <= 1) return@mapNotNull null
            Triple(href, path, a.text().trim())
        }
        fun pick(pathRx: Regex, textRx: Regex, rowRx: Regex): List<String> {
            fun of(match: (Triple<String, String, String>) -> Boolean) = links.filter(match).sortedBy { it.second.length }.map { it.first }
            return of { pathRx.matches(it.second) } +
                of { textRx.matches(it.third) && it.second.trim('/').count { c -> c == '/' } <= 1 } +
                of { rowRx.matches(it.second) }
        }
        val tv = pick(tvPath, tvText, tvRow)
        val movie = pick(moviePath, movieText, movieRow)
        // A site with a row for one kind has the other at the same place, linked or not.
        val tvToo = movie.filter { it.endsWith("/popular/movie") }.map { it.removeSuffix("movie") + "tv" }
        val movieToo = tv.filter { it.endsWith("/popular/tv") }.map { it.removeSuffix("tv") + "movie" }
        return Candidates((tv + tvToo).distinct(), (movie + movieToo).distinct())
    }

    /** What a menu button to the full list says, as a JavaScript pattern. */
    fun menuLabel(kind: ShowKind): String = if (kind == ShowKind.Tv) {
        """^(all\s+)?(tv|tv[ -]?shows?|tv[ -]?series|series|shows)$"""
    } else {
        """^(all\s+)?(movies?|films?)$"""
    }

    private fun hostOf(url: String) = runCatching { URI(url).host?.removePrefix("www.") }.getOrNull()
}
// <-- KANSHO
