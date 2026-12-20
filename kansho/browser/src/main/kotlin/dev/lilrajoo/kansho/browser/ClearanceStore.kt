package dev.lilrajoo.kansho.browser

import android.content.Context
import android.webkit.CookieManager

// KANSHO -->
/**
 * Remembers which user agent earned each clearance, so the app's OkHttp client can present the same one to that
 * host. Cloudflare ties `cf_clearance` to the user agent, and Gecko's differs from the app's.
 */
class ClearanceStore(context: Context) {
    private val prefs = context.getSharedPreferences("kansho_clearance", Context.MODE_PRIVATE)

    fun userAgentFor(host: String): String? {
        var h = host.lowercase()
        while (true) {
            prefs.getString(h, null)?.let { return it }
            if ('.' !in h) return null
            h = h.substringAfter('.')
        }
    }

    /** Copies [cookie] into Android's CookieManager (used by OkHttp and the WebView) and remembers its user agent. */
    fun apply(cookie: ClearanceCookie): Boolean {
        if (!cookie.isValid) return false
        CookieManager.getInstance().setCookie(cookie.url, cookie.toSetCookie())
        CookieManager.getInstance().flush()
        if (cookie.userAgent.isNotBlank()) prefs.edit().putString(cookie.host, cookie.userAgent).apply()
        return true
    }
}
// <-- KANSHO
