package dev.lilrajoo.kansho.browser

import android.content.Context
import dev.lilrajoo.kansho.adblock.AdblockManager
import dev.lilrajoo.kansho.adblock.PopupPolicy
import eu.kanade.tachiyomi.network.ClearanceUserAgents
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.WebExtension

/** A media stream the browser saw a page request. */
data class CapturedMedia(val url: String, val page: String, val headers: Map<String, String>)

// KANSHO -->
/** "Ep 5 of 12 watched · Continue Ep 6": [text] is the summary, [continueLabel] the button (null when finished), [nextUrl] the next episode's page. */
data class EpisodeProgress(val text: String, val continueLabel: String?, val nextUrl: String?)
// <-- KANSHO

/** Where the app plugs into the browser. Set once by the app. */
interface KanshoBrowserHost {
    /** "Play in Kanshō": hand a captured stream, with the headers it needs, to the player. */
    fun playMedia(media: CapturedMedia)

    // KANSHO -->
    /** Secondary choice: hand the stream to another installed video player. */
    fun playMediaExternal(media: CapturedMedia)
    // <-- KANSHO

    /** "Save to library": save the current page as a library entry backed by its website source. */
    fun saveToLibrary(url: String, title: String)

    // KANSHO -->
    /** "Add this site to Kanshō": run detection on the current page; if that fails, start teach mode on it. */
    fun addSiteFromPage(url: String)

    /** Teach mode finished: the selectors the user tapped, for the site the teach started on. */
    fun teachDone(startUrl: String, picks: TeachPicks)

    /** Watch progress for the library show whose page this is, or null if the page isn't a library show. */
    suspend fun episodeProgress(url: String): EpisodeProgress?

    /** Asks for the device lock (biometric or credential); true when it was passed or none is set up. */
    suspend fun authenticate(activity: android.app.Activity, title: String): Boolean
    // <-- KANSHO
}

/** Process-wide browser state: the Gecko runtime, extensions, the store and what the Kanshō extension reports. */
object KanshoBrowser {
    var host: KanshoBrowserHost? = null

    private lateinit var appContext: Context
    private var geckoRuntime: GeckoRuntime? = null
    lateinit var store: BrowserStore
        private set
    // KANSHO -->
    lateinit var clearance: ClearanceStore
        private set
    // <-- KANSHO
    lateinit var popupPolicy: PopupPolicy
        private set

    private val _media = MutableStateFlow<List<CapturedMedia>>(emptyList())
    val media: StateFlow<List<CapturedMedia>> = _media.asStateFlow()

    private val _cloudflare = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** The URL of every Cloudflare challenge the browser met. The user completes it in the page. */
    val cloudflare: SharedFlow<String> = _cloudflare.asSharedFlow()

    @Synchronized
    fun runtime(context: Context): GeckoRuntime {
        geckoRuntime?.let { return it }
        appContext = context.applicationContext
        store = BrowserStore(appContext)
        // KANSHO -->
        clearance = ClearanceStore(appContext)
        ClearanceUserAgents.provider = { host -> clearance.userAgentFor(host) }
        // <-- KANSHO
        // KANSHO -->
        // Private tabs close when the last activity stops (the app goes to the background).
        (appContext as? android.app.Application)?.registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            private var started = 1 // the activity that created the browser is already started
            override fun onActivityStarted(activity: android.app.Activity) {
                started++
            }

            override fun onActivityStopped(activity: android.app.Activity) {
                started--
                if (started <= 0 && !activity.isChangingConfigurations && store.closePrivateInBackground) BrowserHolder.closePrivate()
                if (started <= 0 && !activity.isChangingConfigurations) BrowserHolder.privateUnlocked = false
            }

            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
        // <-- KANSHO
        popupPolicy = PopupPolicy(store.popupAllowed) { store.setPopupAllowed(it) }
        val rt = GeckoRuntime.create(
            appContext,
            GeckoRuntimeSettings.Builder()
                .aboutConfigEnabled(false)
                .remoteDebuggingEnabled(false)
                .build(),
        )
        geckoRuntime = rt
        AdblockManager.install(rt)
        // ensureBuiltIn only reloads the extension when its manifest "version" changes: bump it with every JS edit.
        rt.webExtensionController.ensureBuiltIn(KANSHO_URI, KANSHO_ID).accept({ ext ->
            ext?.setMessageDelegate(messageDelegate, "kansho")
        }, { error ->
            // KANSHO -->
            // Without this helper no media is captured and no Cloudflare check is noticed; say so instead of failing silently.
            android.util.Log.w("KanshoBrowser", "Kanshō helper extension failed to install", error)
            // <-- KANSHO
        })
        return rt
    }

    fun clearMedia() {
        _media.value = emptyList()
    }

    private val messageDelegate = object : WebExtension.MessageDelegate {
        override fun onMessage(nativeApp: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any>? {
            val json = message as? JSONObject ?: return null
            when (json.optString("type")) {
                "media" -> {
                    val headers = json.optJSONObject("headers")?.let { h ->
                        h.keys().asSequence().associateWith { k -> h.optString(k) }
                    }.orEmpty()
                    val item = CapturedMedia(json.optString("url"), json.optString("page"), headers)
                    _media.value = (_media.value.filterNot { it.url == item.url } + item).takeLast(50)
                }
                "cloudflare" -> _cloudflare.tryEmit(json.optString("url"))
                "cookie" -> bridgeClearance(json)
                // KANSHO -->
                // A plain string: GeckoView rejects a JSONObject reply ("Invalid event data for callback").
                "teach-state" -> return GeckoResult.fromValue(Teach.activeStepName())
                "teach-pick" -> {
                    val step = runCatching { TeachStep.valueOf(json.optString("step").uppercase()) }.getOrNull()
                    if (step != null && json.optString("selector").isNotBlank()) {
                        Teach.pickAndAdvance(step, TeachPick(json.optString("selector"), json.optInt("count"), json.optString("sample")))
                    }
                }
                // <-- KANSHO
            }
            return null
        }
    }

    // KANSHO -->
    /**
     * Copies the `cf_clearance` cookie the user earned by completing a check in the browser into Android's
     * CookieManager, which OkHttp (and so extensions) use, and records the user agent that earned it.
     */
    private fun bridgeClearance(c: JSONObject) {
        clearance.apply(
            ClearanceCookie(
                name = c.optString("name"),
                value = c.optString("value"),
                domain = c.optString("domain"),
                path = c.optString("path", "/"),
                secure = c.optBoolean("secure", true),
                expires = c.optDouble("expires", 0.0),
                userAgent = c.optString("ua"),
            ),
        )
    }
    // <-- KANSHO

    private const val KANSHO_URI = "resource://android/assets/extensions/kansho/"
    private const val KANSHO_ID = "kansho@lilrajoo.dev"
}
