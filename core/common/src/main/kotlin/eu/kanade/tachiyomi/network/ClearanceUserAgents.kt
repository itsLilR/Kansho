package eu.kanade.tachiyomi.network

// KANSHO -->
/** Lets the browser module tell the network layer which user agent earned a host's clearance cookie. */
object ClearanceUserAgents {
    @Volatile
    var provider: (host: String) -> String? = { null }
}
// <-- KANSHO
