package dev.lilrajoo.kansho.browser

// KANSHO -->
/** A click on a link, as the page script saw it: the repeated-card selector of the clicked element and where it led. */
data class LearnClick(val selector: String, val count: Int, val href: String, val fromUrl: String)

/** What a freshly loaded page looked like. */
data class PageSignals(
    val url: String,
    /** Links that look like episodes (S/E, "Episode 4", repeated sibling links). */
    val episodeLinks: Int = 0,
    val episodeSelector: String? = null,
    val episodeSelectorCount: Int = 0,
    val hasPlayer: Boolean = false,
    val videoSelector: String? = null,
)

/** What has been learned about one site so far. */
data class LearnedPicks(val show: String, val episode: String?, val video: String?, val listUrl: String)

/**
 * Learns a site's selectors from ordinary browsing, per host, with no model: a click on card selector X that led to a
 * page with an episode list is evidence that X is a show card; a click on Y that led to a page with a player (or a
 * captured stream) is evidence that Y is an episode link. Once one show selector has led to two different shows and
 * matches at least [MIN_ITEMS] items on its list page, the site is considered learned.
 */
class AutoLearner {
    private class Evidence {
        val hrefs = mutableSetOf<String>()
        var maxCount = 0
        var listUrl = ""
    }

    private class Site {
        var pending: Pair<LearnClick, Long>? = null
        var awaitingMedia: Triple<LearnClick, String, Long>? = null
        val show = mutableMapOf<String, Evidence>()
        val episode = mutableMapOf<String, Evidence>()
        val episodeCandidates = mutableMapOf<String, Int>()
        val videoVotes = mutableMapOf<String, Int>()
        var emitted: LearnedPicks? = null
    }

    private val sites = mutableMapOf<String, Site>()
    private val ignored = mutableSetOf<String>()

    @Synchronized
    fun ignore(host: String) {
        ignored += host
        sites.remove(host)
    }

    @Synchronized
    fun isIgnored(host: String) = host in ignored

    @Synchronized
    fun onClick(host: String, click: LearnClick, now: Long) {
        if (host in ignored) return
        site(host).pending = click to now
    }

    @Synchronized
    fun onPage(host: String, page: PageSignals, now: Long): LearnedPicks? {
        if (host in ignored) return null
        val s = site(host)
        val (click, at) = s.pending ?: return null
        if (now - at > CLICK_TTL_MS || normalize(click.href) != normalize(page.url)) return null
        val isShow = page.episodeLinks >= MIN_ITEMS
        when {
            isShow -> {
                s.pending = null
                s.show.getOrPut(click.selector) { Evidence() }.add(click, normalize(click.href))
                if (page.episodeSelector != null && page.episodeSelectorCount >= MIN_ITEMS) {
                    s.episodeCandidates.merge(page.episodeSelector, 1, Int::plus)
                }
            }
            page.hasPlayer -> {
                s.pending = null
                movieEvidence(s, click) // KANSHO: a poster that opens a movie's page is a show too
                s.episode.getOrPut(click.selector) { Evidence() }.add(click, normalize(click.href))
                page.videoSelector?.let { s.videoVotes.merge(it, 1, Int::plus) }
            }
            else -> {
                // Not clear yet: a stream request may still show this was an episode page.
                s.awaitingMedia = Triple(click, page.url, now)
                s.pending = null
                movieEvidence(s, click) // KANSHO
            }
        }
        return result(s)
    }

    /** A stream was requested by [pageUrl]. */
    @Synchronized
    fun onMedia(host: String, pageUrl: String, now: Long): LearnedPicks? {
        if (host in ignored) return null
        val s = sites[host] ?: return null
        val (click, url, at) = s.awaitingMedia ?: return null
        if (now - at > MEDIA_TTL_MS || normalize(url) != normalize(pageUrl)) return null
        s.awaitingMedia = null
        s.episode.getOrPut(click.selector) { Evidence() }.add(click, normalize(click.href))
        return result(s)
    }

    /** A card from a list (not from a show's own episode list) that opened a page without episodes: a movie. */
    private fun movieEvidence(s: Site, click: LearnClick) {
        if (click.count < MIN_ITEMS) return
        val from = normalize(click.fromUrl)
        if (s.show.values.any { from in it.hrefs }) return
        s.show.getOrPut(click.selector) { Evidence() }.add(click, normalize(click.href))
    }

    private fun Evidence.add(click: LearnClick, href: String) {
        hrefs += href
        maxCount = maxOf(maxCount, click.count)
        listUrl = click.fromUrl
    }

    private fun result(s: Site): LearnedPicks? {
        val (showSel, showEv) = s.show.filter { it.value.hrefs.size >= MIN_SHOWS && it.value.maxCount >= MIN_ITEMS }
            .maxByOrNull { it.value.hrefs.size } ?: return null
        val episode = s.episode.filter { it.value.maxCount >= 1 }.maxByOrNull { it.value.hrefs.size }?.key
            ?: s.episodeCandidates.filter { it.value >= MIN_SHOWS }.maxByOrNull { it.value }?.key
        val video = s.videoVotes.maxByOrNull { it.value }?.key
        val picks = LearnedPicks(showSel, episode, video, showEv.listUrl)
        val before = s.emitted
        val changed = before == null || before.show != picks.show ||
            (before.episode != picks.episode && picks.episode != null && (before.episode == null || s.episode.isNotEmpty())) ||
            (before.video == null && picks.video != null)
        if (!changed) return null
        s.emitted = picks
        return picks
    }

    private fun site(host: String) = sites.getOrPut(host) { Site() }

    companion object {
        const val MIN_SHOWS = 2
        const val MIN_ITEMS = 3
        private const val CLICK_TTL_MS = 30_000L
        private const val MEDIA_TTL_MS = 20_000L

        /** A URL without fragment, scheme and trailing slash, so a redirect to the same page still matches. */
        fun normalize(url: String): String =
            url.substringBefore('#').substringAfter("://").removePrefix("www.").trimEnd('/').lowercase()
    }
}
// <-- KANSHO
