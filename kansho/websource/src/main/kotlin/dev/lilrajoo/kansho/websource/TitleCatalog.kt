package dev.lilrajoo.kansho.websource

import org.jsoup.nodes.Document
import java.text.Normalizer

// KANSHO -->
/** A title in the outside catalogue (TMDB). */
data class CatalogTitle(val id: Long, val kind: ShowKind, val title: String, val year: Int?, val poster: String?)

data class CatalogPage(val titles: List<CatalogTitle>, val hasNext: Boolean)

data class CatalogEpisode(val season: Int, val number: Int, val name: String?, val seasonId: Long? = null, val id: Long? = null)

enum class CatalogSort(val label: String) { Popular("Popular"), TopRated("Top rated"), Newest("Newest") }

/** TMDB's genres, under one name for TV and movies where both have a matching one. */
object CatalogGenres {
    private val tv = linkedMapOf(
        "Action & Adventure" to 10759, "Animation" to 16, "Comedy" to 35, "Crime" to 80, "Documentary" to 99, "Drama" to 18,
        "Family" to 10751, "Kids" to 10762, "Mystery" to 9648, "Reality" to 10764, "Sci-Fi & Fantasy" to 10765,
        "War & Politics" to 10768, "Western" to 37,
    )
    private val movie = linkedMapOf(
        "Action & Adventure" to 28, "Animation" to 16, "Comedy" to 35, "Crime" to 80, "Documentary" to 99, "Drama" to 18,
        "Family" to 10751, "Horror" to 27, "Mystery" to 9648, "Romance" to 10749, "Sci-Fi & Fantasy" to 878, "Thriller" to 53,
        "War & Politics" to 10752, "Western" to 37,
    )
    val names: List<String> = (tv.keys + movie.keys).distinct().sorted()

    fun id(kind: ShowKind, name: String): Int? = (if (kind == ShowKind.Tv) tv else movie)[name]
}

/**
 * How a site addresses a title. Many sites are built on TMDB and put its id in the address
 * ("/series/5920-the-mentalist-2008"), which means the whole catalogue can be listed and searched without loading
 * their JavaScript-built pages. Templates hold {id}, {slug} and {year}.
 */
object TitleAddress {
    /** Selects links to the title's own episodes or player: "/watch/tv/456/1/1" on "/series/456-some-show". */
    fun ownLinks(url: String): String? =
        parts(url)?.id?.let { id -> """a[href*="/$id/"], a[href*="/$id?"], a[href$="/$id"]""" }
            // Behind a '#' the front page is there first, with links enough to be taken for the title's page.
            ?: PageAddress.ownName(url)?.takeIf { PageAddress.isRoute(url) }?.let { name ->
                listOf("watch", "play", "episode").joinToString { """a[href*="$name"][href*="$it"]""" }
            }

    private val shape = Regex("""^(.*/(?:tmdb-(?:[a-z]+-)?)?)(\d+)(?:-([^/?#]+))?(/?)$""")
    private val endsInYear = Regex("""^(.+)-((?:19|20)\d{2})$""")

    /** A title's address taken apart. */
    data class Parts(val prefix: String, val id: Long, val slug: String?, val year: Int?, val slash: String)

    fun parts(url: String): Parts? {
        val m = shape.find(PageAddress.page(url).substringBefore('?')) ?: return null
        val id = m.groupValues[2].toLongOrNull() ?: return null
        val slug = m.groupValues[3].ifEmpty { null }
        val withYear = slug?.let { endsInYear.find(it) }
        return Parts(m.groupValues[1], id, withYear?.groupValues?.get(1) ?: slug, withYear?.groupValues?.get(2)?.toInt(), m.groupValues[4])
    }

    /** The template most of [urls] follow, or null when they have no ids in a common place. */
    fun learn(urls: List<String>, least: Int = 4): String? {
        val all = urls.mapNotNull(::parts)
        val same = all.groupBy { it.prefix to it.slash }.values.maxByOrNull { it.size } ?: return null
        if (same.size < least || same.size < urls.size * 0.6) return null
        val slugs = same.count { it.slug != null } * 2 > same.size
        val years = same.count { it.year != null } * 2 > same.size
        return same[0].prefix + "{id}" + (if (slugs) "-{slug}" else "") + (if (years) "-{year}" else "") + same[0].slash
    }

    fun fill(template: String, t: CatalogTitle): String = template
        .replace("{id}", t.id.toString())
        .replace("-{slug}", slug(t.title).let { if (it.isEmpty()) "" else "-$it" })
        .replace("-{year}", t.year?.let { "-$it" }.orEmpty())

    fun slug(title: String): String = Normalizer.normalize(title, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .lowercase().replace(Regex("['’]"), "").replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-')

    /** True when the catalogue's [names] for an address's id fit the card or the address itself. */
    fun matches(card: Card, names: List<String>): Boolean {
        val said = setOfNotNull(slug(TitleCleaner.clean(card.title)), slug(card.title), parts(card.url)?.slug).filter { it.isNotEmpty() }
        return names.any { slug(it) in said }
    }
}

/** Picks the list of titles out of a TV or movie page, which also has banners, themes and top-tens. */
object KindPage {
    /** "/title/dune" says it is a title, not which kind. */
    private val neutral = Regex("""(?i)^/titles?/[^/?]+/?$""")
    private val notTitle = Regex("""(?i)/(watch|lists?|collections?|playlists?)/""")

    fun cards(doc: Document, saved: ListingSelectors?, kind: ShowKind): List<Card> {
        // "/series?theme=anime" on "/series" is a filter of this page, not a title.
        val here = PageAddress.page(doc.location()).substringBefore('?').trimEnd('/')
        fun isTitle(url: String) = PageAddress.page(url).substringBefore('?').trimEnd('/') != here
        // Addresses that say what they are decide; a site whose addresses don't is taken at its word.
        val telling = doc.select("a[href]").map { it.absUrl("href") }.filter { isTitle(it) && ShowKind.of(it) != null }.toSet().size >= 4
        fun read(fits: (String) -> Boolean): List<Card> {
            fun of(l: ListingSelectors?): List<Card> = l?.let { PageAnalyzer.parseListing(doc, it) }.orEmpty().filter { fits(it.url) }
            return listOf(of(saved), of(PageAnalyzer.detectListing(doc) { fits(it.absUrl("href")) })).maxBy { it.size }
        }
        val sure = read { isTitle(it) && (!telling || ShowKind.of(it) == kind) }
        if (sure.size >= 4 || !telling) return sure
        // "/title/dune" among the "/movie/…" of a movie page doesn't say what it is, but isn't a show either.
        val likely = read { url -> isTitle(url) && ShowKind.of(url).let { it == kind || it == null } }
        return if (likely.count { ShowKind.of(it.url) == kind } * 2 > likely.size) likely else sure
    }

    /** Search results: shows and movies together, often few, and next to people or lists that match too. */
    fun results(page: Document, saved: ListingSelectors?): List<Card> {
        // Banners and menus around the page's main part show the same titles whatever was searched for.
        val main = page.select("main, [role=main]").takeIf { it.isNotEmpty() && PageAddress.isRoute(page.location()) }
        val doc = if (main == null) page else page.clone().also { it.body().html(main.outerHtml()) }
        val titles = PageAnalyzer.parseListing(doc, ListingSelectors("a[href]:has(img)")).filter { ShowKind.of(it.url) != null || neutral.containsMatchIn(PageAddress.path(it.url).orEmpty()) }
        // "/list/abc-best-movie" is someone's list and "/watch/movie/1" a banner, unless that's all there is.
        if (titles.isNotEmpty()) return titles.filterNot { notTitle.containsMatchIn(it.url) }.ifEmpty { titles }
        return listOf(PageAnalyzer.parseListing(doc, saved), PageAnalyzer.parseListing(doc, PageAnalyzer.detectListing(doc))).maxBy { it.size }
    }
}
// <-- KANSHO
