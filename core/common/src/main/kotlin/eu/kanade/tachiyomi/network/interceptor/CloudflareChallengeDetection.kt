package eu.kanade.tachiyomi.network.interceptor

// KANSHO -->
/**
 * Detection of Cloudflare challenge pages. Only detects: it never solves or evades a check. The user completes it.
 * Shared by the OkHttp interceptor and the built-in browser so both agree on what a challenge is.
 */
object CloudflareChallengeDetection {

    private val SERVERS = arrayOf("cloudflare-nginx", "cloudflare")

    /**
     * The official signal: `cf-mitigated: challenge`.
     * https://developers.cloudflare.com/cloudflare-challenges/challenge-types/challenge-pages/detect-response/
     */
    fun isChallengeHeaders(cfMitigated: String?, server: String?): Boolean {
        return cfMitigated.equals("challenge", ignoreCase = true) && server?.lowercase() in SERVERS
    }

    /** Heuristic for a page that has no header to look at, such as a snippet of an HTML body. */
    fun isChallengeHtml(html: String): Boolean {
        return "/cdn-cgi/challenge-platform/" in html ||
            ("<title>Just a moment" in html && "cloudflare" in html.lowercase())
    }
}
// <-- KANSHO
