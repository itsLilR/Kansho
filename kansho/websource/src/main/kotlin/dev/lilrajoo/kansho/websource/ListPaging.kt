package dev.lilrajoo.kansho.websource

import org.jsoup.nodes.Document

// KANSHO -->
/** Finds the next page of a list from numbered page links when the page has no "next" link. */
object ListPaging {
    private val numbered = listOf(
        Regex("""([?&](?:page|paged|p|pg)=)(\d+)"""),
        Regex("""(/page/)(\d+)"""),
        Regex("""(/page-)(\d+)"""),
    )

    /** The page number [url] points at when it follows one of the known patterns, else null. */
    fun pageOf(url: String): Int? = numbered.firstNotNullOfOrNull { it.find(url)?.groupValues?.get(2)?.toIntOrNull() }

    /** [url] (page [page]) with its page number replaced by [target], or null if the pattern is unknown. */
    fun withPage(url: String, target: Int): String? =
        numbered.firstNotNullOfOrNull { rx -> rx.find(url)?.let { url.replaceRange(it.groups[2]!!.range, target.toString()) } }

    /**
     * The link to page [page] + 1: an anchor whose address is the current one (or any numbered link) with that page number.
     * The first page often carries no number, so `?page=2` / `/page/2` links are taken as page 2 there.
     */
    fun nextUrl(doc: Document, url: String, page: Int): String? {
        val want = page + 1
        val hrefs = doc.select("a[href]").map { it.absUrl("href").substringBefore('#') }.filter { it.startsWith("http") && it != url }
        val sameBase = hrefs.filter { h -> pageOf(h) == want && stripPage(h) == stripPage(url) }
        return sameBase.firstOrNull()
    }

    private fun stripPage(u: String): String =
        numbered.fold(u) { acc, rx -> acc.replace(rx, "").trimEnd('?', '&') }.trimEnd('/')
}
// <-- KANSHO
