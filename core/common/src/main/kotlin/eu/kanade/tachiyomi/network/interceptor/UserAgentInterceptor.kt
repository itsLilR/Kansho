package eu.kanade.tachiyomi.network.interceptor

import eu.kanade.tachiyomi.network.ClearanceUserAgents
import okhttp3.Interceptor
import okhttp3.Response

class UserAgentInterceptor(
    private val defaultUserAgentProvider: () -> String,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        return if (originalRequest.header("User-Agent").isNullOrEmpty()) {
            val newRequest = originalRequest
                .newBuilder()
                .removeHeader("User-Agent")
                // KANSHO -->
                // A host the user passed a browser check on must see the user agent that earned the clearance
                .addHeader("User-Agent", ClearanceUserAgents.provider(originalRequest.url.host) ?: defaultUserAgentProvider())
                // <-- KANSHO
                .build()
            chain.proceed(newRequest)
        } else {
            chain.proceed(originalRequest)
        }
    }
}
