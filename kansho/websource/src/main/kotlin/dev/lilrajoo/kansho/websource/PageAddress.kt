package dev.lilrajoo.kansho.websource

import java.net.URI

// KANSHO -->
/**
 * Page addresses. A '#' usually points at a place on the page, but some sites keep the address of the page itself
 * behind it ("https://shows.example/#/tv/some-show"). The server never sees that part, only the site's JavaScript does.
 */
object PageAddress {
    private val route = Regex("""#!?/[^/]""")

    /** Read by hand, as a search address with "{query}" in it is not a valid one. */
    private val origin = Regex("""^https?://([^/?#:@]+)""")

    fun isRoute(url: String): Boolean = route.containsMatchIn(url)

    /** [url] without the place on the page. */
    fun page(url: String): String = if (isRoute(url)) url else url.substringBefore('#')

    /** Path and query of the page, wherever the site keeps them; null when [url] isn't an address. */
    fun path(url: String): String? {
        if (isRoute(url)) return "/" + url.substringAfter('#').removePrefix("!").removePrefix("/")
        return runCatching { URI(url).let { it.path.orEmpty() + (it.query?.let { q -> "?$q" } ?: "") } }.getOrNull()
    }

    /** What the site calls the title at [url]: the last part of its address, when that is more than a word. */
    fun ownName(url: String): String? = path(url)?.substringBefore('?')?.trimEnd('/')?.substringAfterLast('/')
        ?.takeIf { (it.length >= 3 && it.any(Char::isDigit)) || '-' in it }
        ?.takeIf { it.matches(Regex("[A-Za-z0-9_.~-]+")) }

    fun host(url: String): String? = origin.find(url)?.groupValues?.get(1)?.lowercase()?.removePrefix("www.")

    fun sameSite(a: String, b: String): Boolean {
        val x = host(a) ?: return false
        val y = host(b) ?: return false
        return x == y || x.endsWith(".$y") || y.endsWith(".$x")
    }
}
// <-- KANSHO
