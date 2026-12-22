package dev.lilrajoo.kansho.websource

import eu.kanade.tachiyomi.network.interceptor.BotCheckException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

// KANSHO -->
/** What to tell the user when a site shows nothing: what happened, and what they can do about it. */
internal object SiteProblems {
    fun botCheck(site: String) =
        "$site wants to check that you're not a bot. Open it in the browser, pass the check yourself, then try again."

    fun browserOnly(site: String) =
        "$site only lets browsers in, so its shows can't be listed here. Watch it in the browser instead."

    fun http(site: String, code: Int) = when (code) {
        401, 403 -> "$site refused the request ($code). Open it in the browser to see if it wants you to sign in."
        404, 410 -> "This page no longer exists on $site ($code). If the site has changed, remove it and add it again."
        429 -> "$site says there were too many requests. Wait a few minutes, then try again."
        in 500..599 -> "$site is having problems ($code). Try again later."
        else -> "$site answered with an error ($code)."
    }

    fun unreachable(site: String, e: IOException) = when {
        generateSequence<Throwable>(e) { it.cause }.take(5).any { it is BotCheckException } -> botCheck(site)
        e is SocketTimeoutException -> "$site took too long to answer. Try again in a moment."
        e is SSLException -> "Couldn't make a secure connection to $site. Try again later, or on another network."
        else -> "Couldn't reach $site. Check your connection; if that works, the site may be down."
    }

    fun stayedEmpty(site: String) =
        "$site opened, but the page stayed empty. Try again, or open it in the browser to see what it shows."

    fun noList(site: String) =
        "Couldn't find a list of shows or movies on this page of $site. Open it in the browser, go to a page with a list and choose Teach Kanshō."

    fun noKind(site: String, kind: ShowKind) =
        "Couldn't find a list of ${if (kind == ShowKind.Tv) "TV shows" else "movies"} on $site."
}
// <-- KANSHO
