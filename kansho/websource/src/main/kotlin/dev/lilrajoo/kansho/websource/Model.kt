package dev.lilrajoo.kansho.websource

import kotlinx.serialization.Serializable

// KANSHO -->
/** One step of the detection run, shown in the source's detection report. */
@Serializable
data class ReportStep(val name: String, val ok: Boolean, val detail: String)

@Serializable
data class DetectionReport(val steps: List<ReportStep> = emptyList()) {
    fun render(): String = steps.joinToString("\n") { (if (it.ok) "✓ " else "✗ ") + it.name + ": " + it.detail }
}

/** How listing pages are read: a CSS selector for the repeated item; link/title/image are found inside it. */
@Serializable
data class ListingSelectors(val item: String)

/** Everything the generic source needs to know about one site. Stored as JSON. */
@Serializable
data class SiteConfig(
    val id: Long,
    val name: String,
    val baseUrl: String,
    val iconUrl: String? = null,
    /** Contains `{query}`; absolute or relative to [baseUrl]. Null when no search was found. */
    val searchTemplate: String? = null,
    val listingUrl: String,
    val listing: ListingSelectors? = null,
    val report: DetectionReport = DetectionReport(),
    /** Selectors the user taught by tapping, used instead of detection where present. */
    val taught: TeachSelectors? = null,
    /** true = show the real site in the browser, false = parsed list, null = automatic. */
    val live: Boolean? = null,
    // KANSHO -->
    /** The site's own pages, found and verified at detection. Null = the site has no such page. */
    val popularUrl: String? = null,
    val latestUrl: String? = null,
    val trendingUrl: String? = null,
    /** Full list pages for TV shows and for movies. Null = none found. */
    val tvUrl: String? = null,
    val movieUrl: String? = null,
    /** False for sites saved before these lists existed: they are looked for on the next listing load. */
    val kindsChecked: Boolean = false,
    /** Which version of the list finder looked at the site; older results are looked at again. */
    val kindsVersion: Int = 0,
    /** How the site addresses a title by its TMDB id (see [TitleAddress]), checked against TMDB. Null = it doesn't. */
    val tvAddress: String? = null,
    val movieAddress: String? = null,
    // <-- KANSHO
) {
    /** Automatic: the real site when no list of shows could be read (detection partial or JS-rendered). */
    fun useLive(): Boolean = live ?: (listing == null && taught?.show == null)
}

/** CSS selectors from teach mode. [show] is mirrored into [SiteConfig.listing]. */
@Serializable
data class TeachSelectors(val show: String? = null, val episode: String? = null, val video: String? = null)

data class Card(val url: String, val title: String, val thumbnail: String?)

data class EpisodeLink(val url: String, val name: String, val number: Float, val season: Int? = null)

enum class VideoKind { DIRECT, HLS, DASH, EMBED }

data class VideoCandidate(val url: String, val kind: VideoKind, val label: String = "")

data class PageMeta(
    val title: String?,
    val description: String?,
    val image: String?,
    val genres: List<String>,
    /** "Movie", "TVSeries", "Episode" … from JSON-LD, if any. */
    val type: String?,
)

enum class PageKind { LISTING, SERIES, MOVIE_OR_EPISODE, UNKNOWN }

sealed interface DetectionOutcome {
    data class Success(val config: SiteConfig) : DetectionOutcome

    /** A bot check or login wall: the user has to pass it in the browser themselves. */
    data class Blocked(val report: DetectionReport) : DetectionOutcome

    data class Failed(val reason: String, val report: DetectionReport) : DetectionOutcome
}
// <-- KANSHO
