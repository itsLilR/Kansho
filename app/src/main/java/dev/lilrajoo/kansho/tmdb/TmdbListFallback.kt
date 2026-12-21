package dev.lilrajoo.kansho.tmdb

import dev.lilrajoo.kansho.websource.FallbackKind
import dev.lilrajoo.kansho.websource.ListFallback
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
/** TMDB trending/popular titles for websites that have no such pages of their own. Off without a TMDB key. */
class TmdbListFallback : ListFallback {
    private val repo: TmdbRepository get() = Injekt.get()

    override val available: Boolean get() = repo.enabled

    override suspend fun titles(kind: FallbackKind, page: Int): List<String> {
        val client = repo.client() ?: return emptyList()
        val hits = when (kind) {
            FallbackKind.Trending -> client.trending(page)
            FallbackKind.Popular -> client.popular(page)
        }
        return hits.map { it.title }.distinct()
    }

    private val posters = java.util.concurrent.ConcurrentHashMap<String, String>()

    override suspend fun poster(title: String): String? {
        val key = norm(title)
        if (key.isEmpty()) return null
        posters[key]?.let { return it.ifEmpty { null } }
        val client = repo.client() ?: return null
        val hit = runCatching { client.search(title) }.getOrNull().orEmpty()
            .firstOrNull { norm(it.title) == key || norm(it.originalTitle.orEmpty()) == key }
        val url = TmdbImages.poster(hit?.posterPath)
        posters[key] = url.orEmpty()
        return url
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
}
// <-- KANSHO
