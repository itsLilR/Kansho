package dev.lilrajoo.kansho.web

// KANSHO -->
/** Ad and tracker servers a page is read without. Off-screen pages aren't covered by the browser's ad blocker. */
class AdHosts(list: Sequence<String>) {
    private val hosts: Set<String> = list.map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
        .map { it.substringAfterLast(' ').lowercase() }.filter { '.' in it }.toHashSet()

    /** True when [host] or a domain above it is listed, unless it belongs to the page itself. */
    fun blocks(host: String, pageHost: String): Boolean {
        val h = host.lowercase()
        if (site(h) == site(pageHost.lowercase())) return false
        return generateSequence(h) { it.substringAfter('.', "").ifEmpty { null } }.any { it in hosts }
    }

    private fun site(host: String) = host.split('.').takeLast(2).joinToString(".")
}
// <-- KANSHO
