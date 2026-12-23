package dev.lilrajoo.kansho.web

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Application
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.getSystemService
import dev.lilrajoo.kansho.websource.PageAddress
import dev.lilrajoo.kansho.websource.PageRenderer
import dev.lilrajoo.kansho.websource.ShowKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import org.json.JSONArray
import org.json.JSONObject
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.ByteArrayInputStream
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

// KANSHO -->
/**
 * Renders website pages in an off-screen WebView so sites that build their lists with JavaScript can still be read.
 * A few pages at a time and without ads, images or videos, which only slow the page down; a rendered page is reused
 * for a couple of minutes (details and episodes read the same page).
 */
object WebViewRenderer : PageRenderer {
    private val slots by lazy {
        val app = Injekt.get<Application>()
        Semaphore(if (app.getSystemService<ActivityManager>()?.isLowRamDevice == true) 1 else 3)
    }
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val cache = object : LinkedHashMap<String, Pair<Long, String>>() {
        override fun removeEldestEntry(eldest: Map.Entry<String, Pair<Long, String>>) = size > 12
    }
    private const val CACHE_MS = 2 * 60 * 1000L
    private const val TIMEOUT_MS = 25_000L
    private const val POLL_MS = 250L

    /** After this long the page is read even if something on it is still loading. */
    private const val LOAD_MS = 8_000L

    /** How long a loaded page gets to fill in its content, and when to settle for less than what was asked. */
    private const val FILL_MS = 15_000L
    private const val LATE_MS = 5_000L
    private const val SETTLE_MS = 800L
    /** Behind a '#' the front page shows until the site's JavaScript has opened the one asked for. */
    private const val ROUTE_MS = 3_000L
    private const val ROUTE_LATE_MS = 9_000L
    private const val EPISODES_LATE_MS = 12_000L
    private const val PRESS_MS = 10_000L

    /** The page without the screens a site keeps around hidden while it shows another one. */
    private const val HTML = """(function(){
        var all = Array.from(document.querySelectorAll('main, [role=main]'));
        var hidden = all.filter(function(e){ return getComputedStyle(e).display === 'none'; });
        if (hidden.length < all.length) hidden.forEach(function(e){ e.remove(); });
        return document.documentElement.outerHTML;
    })()"""

    private const val STATE =
        "document.readyState + ', ' + document.querySelectorAll('a[href]').length + ' links, ' + " +
            "(document.body ? document.body.innerText.length : 0) + ' characters, ' + innerWidth + 'x' + innerHeight"

    private val adHosts by lazy {
        runCatching {
            Injekt.get<Application>().assets.open("extensions/ublock/assets/thirdparties/pgl.yoyo.org/as/serverlist")
                .bufferedReader().useLines { AdHosts(it) }
        }.getOrElse { AdHosts(emptySequence()) }
    }

    /** Sites that showed nothing without their ads: they are loaded whole from then on. */
    private val wantsAds = ConcurrentHashMap.newKeySet<String>()
    private val media = Regex("""(?i)\.(woff2?|ttf|otf|eot|mp4|webm|m3u8|ts|mp3|m4a)$""")

    override suspend fun render(url: String, waitFor: String?, links: Int): String? {
        val key = "$url|$waitFor|$links"
        // The same page asked for twice is loaded once; different pages don't wait for each other.
        return locks.getOrPut(key) { Mutex() }.withLock {
            synchronized(cache) { cache[key] }
                ?.let { (at, html) -> if (System.currentTimeMillis() - at < CACHE_MS) return@withLock html }
            slots.withPermit {
                val start = System.currentTimeMillis()
                adHosts // read off the main thread
                val html = withTimeoutOrNull(TIMEOUT_MS) {
                    withContext(Dispatchers.Main) { readOnMain(url, waitFor, links) }
                }
                logcat(LogPriority.INFO) {
                    "Page rendered in ${System.currentTimeMillis() - start} ms (${html?.length ?: 0} characters)"
                }
                if (html != null) synchronized(cache) { cache[key] = System.currentTimeMillis() to html }
                html
            }
        }
    }

    override suspend fun follow(url: String, label: String): String? = slots.withPermit {
        adHosts // read off the main thread
        withTimeoutOrNull(TIMEOUT_MS) { withContext(Dispatchers.Main) { readOnMain(url, null, 0, label) } }
    }

    /** The page's HTML, or with [press] the address the button with that text leads to. */
    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun readOnMain(url: String, waitFor: String?, wanted: Int, press: String? = null): String? = suspendCancellableCoroutine { cont ->
        val view = WebView(Injekt.get<Application>())
        val handler = Handler(Looper.getMainLooper())
        val host = Uri.parse(url).host.orEmpty()
        var done = false
        fun finish(html: String?) {
            if (done) return
            done = true
            handler.removeCallbacksAndMessages(null)
            view.stopLoading()
            view.destroy()
            if (cont.isActive) cont.resume(html)
        }
        cont.invokeOnCancellation { handler.post { finish(null) } }

        val sel = waitFor?.let { JSONObject.quote(it) } ?: "null"
        // Content is there when the taught selector matches, or (untaught) when the loaded page has a real number of
        // links; either way only once the page has stopped adding links for a moment.
        fun probe(settled: Boolean, late: Boolean) = """
            (function(){
              var s = $sel, settled = $settled, late = $late, ok = false;
              try {
                // Links of a screen that is kept hidden say nothing about the one being opened.
                var off = Array.from(document.querySelectorAll('main, [role=main]')).filter(function(e){ return getComputedStyle(e).display === 'none'; });
                var count = function(q){ return Array.from(document.querySelectorAll(q)).filter(function(e){ return !off.some(function(m){ return m.contains(e); }); }).length; };
                var n = count('a[href]'), links = settled && n >= 8;
                var k = window.__kansho || { n: -1, same: 0 };
                k.same = n === k.n ? k.same + 1 : 0; k.n = n; window.__kansho = k;
                // A list that grows while scrolling: enough links, or no new ones for a while.
                if ($wanted > 0) ok = links && (n >= $wanted || k.same >= 10);
                // A taught selector the page no longer has: settle for a page with real content after a few seconds.
                else ok = k.same >= 2 && (s ? (count(s) > 0 || (late && links)) : links);
              } catch (e) {}
              window.scrollTo(0, document.body ? document.body.scrollHeight : 0);
              return ok ? $HTML : null;
            })()
        """.trimIndent()
        // What went wrong inside the page, for the log.
        val problems = Collections.synchronizedList(mutableListOf<String>())
        fun note(problem: String) {
            if (problems.size < 8) problems += problem.take(160)
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) note(message.message())
                return true
            }
        }
        val began = SystemClock.uptimeMillis()
        var loadedAt = 0L
        val settle = if (PageAddress.isRoute(url)) ROUTE_MS else SETTLE_MS
        // A show's episodes can come long after the rest of its page.
        val lateAfter = when {
            waitFor != null && ShowKind.of(url) == ShowKind.Tv -> EPISODES_LATE_MS
            PageAddress.isRoute(url) -> ROUTE_LATE_MS
            else -> LATE_MS
        }
        // Presses the button once it is there, then answers with the address as soon as that changes.
        val button = """
            (function(){
              // Some title pages open their first episode by themselves.
              var asked = ${JSONObject.quote(Uri.parse(url).path.orEmpty().trimEnd('/'))};
              if (!window.__from && asked.length > 1 && location.pathname.indexOf(asked + '/') === 0) return location.href;
              if (window.__from) return location.href !== window.__from ? location.href : null;
              var rx = new RegExp(${press?.let { JSONObject.quote(it) } ?: "''"}, 'i');
              var b = Array.from(document.querySelectorAll('button, [role=button], [role=link], [role=tab], [role=menuitem]'))
                .find(function(e){ return rx.test((e.innerText || e.textContent || '').trim()); });
              if (b) { window.__from = location.href; b.click(); }
              return null;
            })()
        """.trimIndent()
        fun poll() {
            if (done) return
            val now = SystemClock.uptimeMillis()
            if (loadedAt == 0L && now - began >= LOAD_MS) loadedAt = now
            val since = if (loadedAt == 0L) -1 else now - loadedAt
            if (press != null) {
                if (since >= PRESS_MS) return finish(null)
                view.evaluateJavascript(if (since >= SETTLE_MS) button else "null") { v ->
                    decode(v)?.let { finish(it) } ?: handler.postDelayed({ poll() }, POLL_MS)
                }
                return
            }
            view.evaluateJavascript(probe(since >= settle, since >= lateAfter)) { v ->
                val html = decode(v)
                when {
                    html != null -> finish(html)
                    since >= FILL_MS -> {
                        wantsAds.add(host)
                        view.evaluateJavascript(STATE) { state ->
                            logcat(LogPriority.WARN) { "Page stayed empty: $state, problems: $problems" }
                        }
                        view.evaluateJavascript(HTML) { finish(decode(it)) }
                    }
                    else -> handler.postDelayed({ poll() }, POLL_MS)
                }
            }
        }
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.blockNetworkImage = true
        view.layout(0, 0, 1080, 2400)
        view.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView, u: String) {
                if (loadedAt == 0L) loadedAt = SystemClock.uptimeMillis()
            }

            override fun onReceivedError(v: WebView, request: WebResourceRequest, error: WebResourceError) =
                note("${error.description} ${request.url.path}")

            override fun onReceivedHttpError(v: WebView, request: WebResourceRequest, response: WebResourceResponse) =
                note("HTTP ${response.statusCode} ${request.url.path}")

            // Called off the main thread.
            override fun shouldInterceptRequest(v: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.isForMainFrame || host in wantsAds) return null
                val skip = media.containsMatchIn(request.url.path.orEmpty()) ||
                    adHosts.blocks(request.url.host.orEmpty(), host)
                return if (skip) WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))) else null
            }
        }
        view.loadUrl(url)
        handler.postDelayed({ poll() }, POLL_MS)
    }

    /** evaluateJavascript hands back a JSON value: a quoted string, or "null". */
    private fun decode(v: String?): String? {
        if (v == null || v == "null") return null
        return runCatching { JSONArray("[$v]").getString(0) }.getOrNull()
    }
}
// <-- KANSHO
