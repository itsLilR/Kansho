package dev.lilrajoo.kansho.adblock

import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension

/**
 * Installs the bundled uBlock Origin into a [GeckoRuntime].
 *
 * The extension is unpacked in `assets/extensions/ublock/`. Its `assets/assets.json` is edited so the default lists are
 * [DEFAULT_LISTS] and nothing regional. Everything else (list management, custom rules, allowlist, element picker) is
 * uBlock Origin's own dashboard, opened from the browser menu.
 */
object AdblockManager {
    const val UBO_ID = "uBlock0@raymondhill.net"
    const val UBO_URI = "resource://android/assets/extensions/ublock/"

    /** uBlock Origin list keys that are enabled out of the box. */
    val DEFAULT_LISTS = listOf(
        "easylist", // EasyList
        "easyprivacy", // EasyPrivacy
        "plowe-0", // Peter Lowe's Ad and tracking server list
        "urlhaus-1", // malware domains (URLhaus)
        "fanboy-cookiemonster", // cookie notices (EasyList Cookie)
        // uBO's own lists, on by default upstream, that fix breakage the lists above cause
        "ublock-filters", "ublock-badware", "ublock-privacy", "ublock-unbreak", "ublock-quick-fixes",
    )

    @Volatile
    var extension: WebExtension? = null
        private set

    fun install(runtime: GeckoRuntime, onResult: (Result<WebExtension>) -> Unit = {}) {
        runtime.webExtensionController.ensureBuiltIn(UBO_URI, UBO_ID).accept(
            { ext ->
                extension = ext
                if (ext != null) onResult(Result.success(ext))
            },
            { error ->
                // KANSHO -->
                android.util.Log.w("AdblockManager", "uBlock Origin failed to install; pages load without the ad blocker", error)
                // <-- KANSHO
                onResult(Result.failure(error ?: IllegalStateException("uBlock Origin install failed")))
            },
        )
    }
}
