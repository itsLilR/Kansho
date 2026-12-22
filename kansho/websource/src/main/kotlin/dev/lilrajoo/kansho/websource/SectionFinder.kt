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
            val href = a.absUrl("href").substringBefore('#')
            if (href.isEmpty() || !href.startsWith("http")) return@mapNotNull null
            if (origin != null && hostOf(href) != origin) return@mapNotNull null
            val path = runCatching { URI(href).let { it.path.orEmpty() + (it.query?.let { q -> "?$q" } ?: "") } }.getOrNull()
                ?: return@mapNotNull null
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

    /** The site's full TV and movie list pages, from its nav links. */
    fun findKinds(doc: Document, baseUrl: String? = null): KindLists {
        val origin = (baseUrl ?: doc.location()).let { hostOf(it) }
        val links = doc.select("a[href]").mapNotNull { a ->
            val href = a.absUrl("href").substringBefore('#')
            if (!href.startsWith("http") || (origin != null && hostOf(href) != origin)) return@mapNotNull null
            val path = runCatching { URI(href).let { it.path.orEmpty() + (it.query?.let { q -> "?$q" } ?: "") } }.getOrNull()
                ?: return@mapNotNull null
            if (path.length <= 1) return@mapNotNull null
            Triple(href, path, a.text().trim())
        }
        fun pick(pathRx: Regex, textRx: Regex): String? {
            fun best(match: (Triple<String, String, String>) -> Boolean) = links.filter(match).minByOrNull { it.second.length }?.first
            return best { pathRx.matches(it.second) }
                ?: best { textRx.matches(it.third) && it.second.trim('/').count { c -> c == '/' } <= 1 }
        }
        val tv = pick(tvPath, tvText)
        val movie = pick(moviePath, movieText)?.takeIf { it != tv }
        return KindLists(tv, movie)
    }

    private fun hostOf(url: String) = runCatching { URI(url).host?.removePrefix("www.") }.getOrNull()
}
// <-- KANSHO
