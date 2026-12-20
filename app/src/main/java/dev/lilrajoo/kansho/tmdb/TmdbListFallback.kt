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
}
// <-- KANSHO
