package dev.lilrajoo.kansho.browser

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebResponse

/** One browser tab: a [GeckoSession] and the state the UI shows for it. */
class BrowserTab(
    context: Context,
    val id: Long,
    private val onPopupBlocked: (tab: BrowserTab, uri: String) -> Unit,
    private val onFullScreen: (Boolean) -> Unit,
    // KANSHO -->
    /** A private tab: no history, and its cookies and storage are discarded when it closes. */
    val private: Boolean = false,
    // <-- KANSHO
) {
    // KANSHO -->
    // Tabs outlive the activity that opened them, so never hold that activity.
    private val context: Context = context.applicationContext
    // <-- KANSHO
    val session = GeckoSession(
        GeckoSessionSettings.Builder().usePrivateMode(private).build(),
    )

    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var progress by mutableStateOf(0)
    var loading by mutableStateOf(false)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var desktop by mutableStateOf(false)

    // KANSHO -->
    /** The address asked for, kept until the first location arrives, so tab restore doesn't lose a tab still loading. */
    var requested by mutableStateOf("")
        private set
    // <-- KANSHO

    // KANSHO -->
    /** When the page last changed: streams captured before that belong to the previous page or episode. */
    var navigatedAt by mutableStateOf(0L)
        private set

    /** True after scrolling down the page; the top bar comes back on scrolling up. */
    var barsHidden by mutableStateOf(false)

    /** The page's playing media, when it has any. */
    private var media: MediaSession? = null

    fun pauseMedia() {
        media?.takeIf { it.isActive }?.pause()
    }

    private var lastScrollY = 0

    /** The element under a long-press, for the context menu. */
    var contextElement by mutableStateOf<GeckoSession.ContentDelegate.ContextElement?>(null)
    // <-- KANSHO

    val host: String get() = runCatching { Uri.parse(url).host }.getOrNull().orEmpty()

    init {
        // KANSHO -->
        val runtime = KanshoBrowser.runtime(this.context) // also creates the store
        // <-- KANSHO
        val store = KanshoBrowser.store
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean,
            ) {
                if (url == null) return
                // KANSHO -->
                if (url.substringBefore('#') != this@BrowserTab.url.substringBefore('#')) navigatedAt = System.currentTimeMillis()
                this@BrowserTab.url = if (url == "about:blank") "" else url
                // <-- KANSHO
                // Per-site settings: desktop mode follows the site
                val wantDesktop = store.siteSettings(host).desktopMode
                if (wantDesktop != desktop) applyDesktop(wantDesktop, reload = true)
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                this@BrowserTab.canGoBack = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                this@BrowserTab.canGoForward = canGoForward
            }

            // New windows / pop-ups are blocked unless the site is allowed. Returning null blocks the window.
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                if (KanshoBrowser.popupPolicy.shouldAllow(host)) {
                    this@BrowserTab.session.loadUri(uri)
                } else {
                    onPopupBlocked(this@BrowserTab, uri)
                }
                return null
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest,
            ): GeckoResult<AllowOrDeny>? = null
        }
        // KANSHO -->
        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                val dy = scrollY - lastScrollY
                lastScrollY = scrollY
                if (scrollY < 40) {
                    barsHidden = false
                } else if (dy > 24) {
                    barsHidden = true
                } else if (dy < -24) {
                    barsHidden = false
                }
            }
        }
        // <-- KANSHO
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                loading = true
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                loading = false
                if (success && !private) store.addHistory(url, title)
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                this@BrowserTab.progress = progress
            }
        }
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                this@BrowserTab.title = title.orEmpty()
            }

            // KANSHO -->
            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement,
            ) {
                if (element.linkUri != null || element.srcUri != null) contextElement = element
            }
            // <-- KANSHO

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) = onFullScreen(fullScreen)

            // Normal browser downloads, handed to Android's DownloadManager
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                download(response.uri, response.headers["Content-Disposition"], response.headers["Content-Type"])
            }
        }
        // KANSHO -->
        session.setMediaSessionDelegate(object : MediaSession.Delegate {
            override fun onActivated(session: GeckoSession, mediaSession: MediaSession) {
                media = mediaSession
            }

            override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
                media = null
            }
        })
        // <-- KANSHO
        session.open(runtime)
    }

    fun applyDesktop(enabled: Boolean, reload: Boolean) {
        desktop = enabled
        session.settings.userAgentMode =
            if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        session.settings.viewportMode =
            if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        if (reload) session.reload()
    }

    fun toggleDesktop() {
        val enabled = !desktop
        // KANSHO -->
        if (host.isNotEmpty()) {
            KanshoBrowser.store.setSiteSettings(host, KanshoBrowser.store.siteSettings(host).copy(desktopMode = enabled))
        }
        // <-- KANSHO
        applyDesktop(enabled, reload = true)
    }

    fun load(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val target = when {
            // KANSHO -->
            // moz-extension: pages (the uBlock dashboard) were turned into "https://moz-extension://..." and went nowhere.
            text.startsWith("http://") || text.startsWith("https://") || text.startsWith("about:") || text.startsWith("moz-extension:") -> text
            // <-- KANSHO
            "." in text && " " !in text -> "https://$text"
            // KANSHO -->
            else -> (SEARCH_ENGINES[KanshoBrowser.store.searchEngine] ?: SEARCH_ENGINES.getValue("duckduckgo")).second + Uri.encode(text)
            // <-- KANSHO
        }
        // KANSHO -->
        requested = target
        // <-- KANSHO
        session.loadUri(target)
    }

    // KANSHO -->
    /** DownloadManager only takes http(s); a blob: or data: link used to throw out of the Gecko callback. */
    fun download(uri: String, disposition: String? = null, mime: String? = null) {
        if (!isDownloadable(uri)) return
        runCatching {
            val name = android.webkit.URLUtil.guessFileName(uri, disposition, mime)
            val request = DownloadManager.Request(Uri.parse(uri))
                .setTitle(name)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            mime?.let { request.setMimeType(it) }
            (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        }
    }
    // <-- KANSHO

    fun close() {
        session.close()
    }
}

// KANSHO -->
internal fun isDownloadable(uri: String): Boolean =
    uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)
// <-- KANSHO
