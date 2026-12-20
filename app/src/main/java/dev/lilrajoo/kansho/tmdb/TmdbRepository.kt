package dev.lilrajoo.kansho.tmdb

import eu.kanade.tachiyomi.network.NetworkHelper
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.data.DatabaseHandler

// KANSHO -->
class TmdbPreferences(private val store: PreferenceStore) {
    /** The user's own TMDB v3 API key or v4 read token. Empty means the feature is off. */
    fun apiKey(): Preference<String> = store.getString("kansho_tmdb_key", "")
}

data class TmdbLink(val tmdbId: Long, val type: MediaType)

/** Links library entries to TMDB ids and caches responses for a week (details) in the app database. */
class TmdbRepository(
    private val handler: DatabaseHandler,
    private val network: NetworkHelper,
    private val prefs: TmdbPreferences,
) {
    val enabled: Boolean get() = prefs.apiKey().get().isNotBlank()

    private val cache = object : TmdbCache {
        override suspend fun get(key: String): String? {
            val row = handler.awaitOneOrNull { tmdbQueries.getCache(key) } ?: return null
            return row.body.takeIf { System.currentTimeMillis() - row.fetched_at < TTL_MS }
        }

        override suspend fun put(key: String, body: String) {
            handler.await { tmdbQueries.putCache(key, body, System.currentTimeMillis()) }
        }
    }

    /** Null when no key is set. */
    fun client(): TmdbClient? = prefs.apiKey().get().trim().takeIf { it.isNotEmpty() }
        ?.let { TmdbClient(network, it, cache) }

    suspend fun link(animeId: Long): TmdbLink? =
        handler.awaitOneOrNull { tmdbQueries.getLink(animeId) }?.let { row ->
            MediaType.entries.firstOrNull { it.path == row.media_type }?.let { TmdbLink(row.tmdb_id, it) }
        }

    suspend fun setLink(animeId: Long, hit: TmdbHit) {
        handler.await { tmdbQueries.upsertLink(animeId, hit.id, hit.type.path) }
    }

    suspend fun clearLink(animeId: Long) {
        handler.await { tmdbQueries.deleteLink(animeId) }
    }

    private companion object {
        const val TTL_MS = 7L * 24 * 60 * 60 * 1000
    }
}
// <-- KANSHO
