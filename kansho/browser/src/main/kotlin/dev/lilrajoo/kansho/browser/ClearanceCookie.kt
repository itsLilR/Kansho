package dev.lilrajoo.kansho.browser

// KANSHO -->
/**
 * A clearance cookie (e.g. Cloudflare's `cf_clearance`) the user earned in the browser by completing a check
 * themselves, plus the user agent that earned it. Nothing here solves or alters a challenge: it only carries the
 * result over to the app's own network stack.
 */
data class ClearanceCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val secure: Boolean = true,
    /** Expiry in epoch seconds; 0 for a session cookie. */
    val expires: Double = 0.0,
    val userAgent: String = "",
) {
    /** The host to key on: the cookie's domain without the leading dot. */
    val host: String get() = domain.trim().removePrefix(".").lowercase()

    val isValid: Boolean get() = name.isNotBlank() && value.isNotEmpty() && host.isNotBlank()

    /** The URL to hand to `CookieManager.setCookie` together with [toSetCookie]. */
    val url: String get() = "https://$host/"

    /** A `Set-Cookie` string. A domain cookie, so it also covers sub-domains like Cloudflare's own scope. */
    fun toSetCookie(nowSeconds: Long = System.currentTimeMillis() / 1000): String = buildString {
        append(name).append('=').append(value)
        append("; Domain=").append(host)
        append("; Path=").append(path.ifBlank { "/" })
        if (expires > 0) append("; Max-Age=").append((expires.toLong() - nowSeconds).coerceAtLeast(0))
        if (secure) append("; Secure")
    }
}
// <-- KANSHO
