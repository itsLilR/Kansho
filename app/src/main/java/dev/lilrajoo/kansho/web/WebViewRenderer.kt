package dev.lilrajoo.kansho.web

import android.annotation.SuppressLint
import android.app.Application
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.lilrajoo.kansho.websource.PageRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.coroutines.resume

// KANSHO -->
/**
 * Renders website pages in an off-screen WebView so sites that build their lists with JavaScript can still be read.
 * One page at a time; a rendered page is reused for a couple of minutes (details and episodes read the same page).
 */
object WebViewRenderer : PageRenderer {
    private val lock = Mutex()
    private val cache = LinkedHashMap<String, Pair<Long, String>>()
    private const val CACHE_MS = 2 * 60 * 1000L
    private const val TIMEOUT_MS = 25_000L
    private const val POLLS = 30
    private const val LATE_POLLS = 10

    override suspend fun render(url: String, waitFor: String?, links: Int): String? = lock.withLock {
        val key = "$url|$waitFor|$links"
        cache[key]?.let { (at, html) -> if (System.currentTimeMillis() - at < CACHE_MS) return@withLock html }
        val html = withTimeoutOrNull(TIMEOUT_MS) { withContext(Dispatchers.Main) { renderOnMain(url, waitFor, links) } }
        if (html != null) {
            cache[key] = System.currentTimeMillis() to html
            while (cache.size > 12) cache.remove(cache.keys.first())
        }
        html
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun renderOnMain(url: String, waitFor: String?, wanted: Int): String? = suspendCancellableCoroutine { cont ->
        val view = WebView(Injekt.get<Application>())
        val handler = Handler(Looper.getMainLooper())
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
        // Content is there when the taught selector matches, or (untaught) when the page has a real number of links.
        fun probe(late: Boolean) = """
            (function(){
              var s = $sel, late = ${if (late) "true" else "false"}, ok = false;
              try {
                var links = document.querySelectorAll('a[href]').length >= 8;
                // A taught selector the page no longer has: settle for a page with real content after a few seconds.
                if ($wanted > 0) {
                  // A list that grows while scrolling: enough links, or no new ones for a while.
                  var n = document.querySelectorAll('a[href]').length, k = window.__kansho || { n: 0, same: 0 };
                  k.same = n === k.n ? k.same + 1 : 0; k.n = n; window.__kansho = k;
                  ok = n >= $wanted || (links && k.same >= 5);
                } else ok = s ? (document.querySelectorAll(s).length > 0 || (late && links)) : links;
              } catch (e) {}
              window.scrollTo(0, document.body ? document.body.scrollHeight : 0);
              return ok ? document.documentElement.outerHTML : null;
            })()
        """.trimIndent()
        var polls = 0
        var started = false
        fun poll() {
            if (done) return
            view.evaluateJavascript(probe(polls >= LATE_POLLS)) { v ->
                val html = decode(v)
                when {
                    html != null -> finish(html)
                    ++polls >= POLLS -> view.evaluateJavascript("document.documentElement.outerHTML") { finish(decode(it)) }
                    else -> handler.postDelayed({ poll() }, 500)
                }
            }
        }
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.blockNetworkImage = true
        view.layout(0, 0, 1080, 2400)
        view.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView, u: String) {
                if (!started) {
                    started = true
                    handler.postDelayed({ poll() }, 800)
                }
            }
        }
        view.loadUrl(url)
    }

    /** evaluateJavascript hands back a JSON value: a quoted string, or "null". */
    private fun decode(v: String?): String? {
        if (v == null || v == "null") return null
        return runCatching { JSONArray("[$v]").getString(0) }.getOrNull()
    }
}
// <-- KANSHO
