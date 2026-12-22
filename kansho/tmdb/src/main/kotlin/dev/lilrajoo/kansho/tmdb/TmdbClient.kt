package dev.lilrajoo.kansho.tmdb

import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

// KANSHO -->
/** Raw-response cache supplied by the app; the client stays storage-agnostic. */
interface TmdbCache {
    suspend fun get(key: String): String?
    suspend fun put(key: String, body: String)
}

class TmdbException(message: String, val code: Int = 0) : Exception(message)

/**
 * TMDB v3 client. [credential] is the user's own key: a 32-char v3 API key or a long v4 read token
 * (sent as a Bearer header). Nothing is bundled.
 */
class TmdbClient(
    private val network: NetworkHelper,
    private val credential: String,
    private val cache: TmdbCache? = null,
) {

    private fun isToken() = credential.length > 60

    private suspend fun get(path: String, params: Map<String, String> = emptyMap()): String {
        val cacheKey = path + params.entries.sortedBy { it.key }.joinToString("&", "?") { "${it.key}=${it.value}" }
        cache?.get(cacheKey)?.let { return it }
        return fetch(path, params).also { cache?.put(cacheKey, it) }
    }

    private suspend fun fetch(path: String, params: Map<String, String>): String {
        val url = "https://api.themoviedb.org/3/$path".toHttpUrl().newBuilder().apply {
            params.forEach { (k, v) -> addQueryParameter(k, v) }
            if (!isToken()) addQueryParameter("api_key", credential)
        }.build()
        val req = Request.Builder().url(url).apply {
            if (isToken()) header("Authorization", "Bearer $credential")
        }.build()
        return withContext(Dispatchers.IO) {
            network.client.newCall(req).execute().use {
                val body = it.body.string()
                if (it.code == 401) throw TmdbException("TMDB rejected the API key", 401)
                if (!it.isSuccessful) throw TmdbException("TMDB error ${it.code}", it.code)
                body
            }
        }
    }

    suspend fun search(query: String, year: Int? = null): List<TmdbHit> {
        val movies = TmdbParser.parseSearch(
            get(
                "search/movie",
                buildMap {
                    put("query", query)
                    year?.let { put("year", it.toString()) }
                },
            ),
            MediaType.Movie,
        )
        val shows = TmdbParser.parseSearch(
            get(
                "search/tv",
                buildMap {
                    put("query", query)
                    year?.let { put("first_air_date_year", it.toString()) }
                },
            ),
            MediaType.Tv,
        )
        return movies + shows
    }

    /** Trending this week, movies and shows mixed (TMDB marks the type per item). */
    suspend fun trending(page: Int = 1): List<TmdbHit> =
        TmdbParser.parseSearch(get("trending/all/week", mapOf("page" to page.toString())))

    suspend fun popular(page: Int = 1): List<TmdbHit> {
        val p = mapOf("page" to page.toString())
        return TmdbParser.parseSearch(get("movie/popular", p), MediaType.Movie) +
            TmdbParser.parseSearch(get("tv/popular", p), MediaType.Tv)
    }

    /** One Discover row. */
    suspend fun discover(request: DiscoverRequest, page: Int = 1): List<TmdbHit> =
        TmdbParser.parseSearch(get(request.path, request.params + ("page" to page.toString())), request.type)

    /** What people who liked a title also liked. */
    suspend fun recommendations(id: Long, type: MediaType): List<TmdbHit> =
        TmdbParser.parseSearch(get("${type.path}/$id/recommendations"), type)

    /** Next unaired episode of a TV show. Always asks TMDB (no cache); the caller keeps its own short cache. */
    suspend fun nextEpisode(tvId: Long): NextEpisode? = NextEpisode.parse(fetch("tv/$tvId", emptyMap()))

    /** Genre names and ids for TV or movies (cached by the client's cache, if it has one). */
    suspend fun genres(type: MediaType): List<TmdbGenre> =
        TmdbParser.parseGenres(get("genre/${type.path}/list"))

    suspend fun details(id: Long, type: MediaType): TmdbDetails =
        TmdbParser.parseDetails(get("${type.path}/$id", mapOf("append_to_response" to "credits")), type)

    suspend fun season(tvId: Long, season: Int): TmdbSeason =
        TmdbParser.parseSeason(get("tv/$tvId/season/$season"))
}
// <-- KANSHO
