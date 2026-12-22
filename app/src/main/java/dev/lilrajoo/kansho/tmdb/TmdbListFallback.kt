package dev.lilrajoo.kansho.tmdb

import dev.lilrajoo.kansho.websource.CatalogEpisode
import dev.lilrajoo.kansho.websource.CatalogGenres
import dev.lilrajoo.kansho.websource.CatalogPage
import dev.lilrajoo.kansho.websource.CatalogSort
import dev.lilrajoo.kansho.websource.CatalogTitle
import dev.lilrajoo.kansho.websource.FallbackKind
import dev.lilrajoo.kansho.websource.ListFallback
import dev.lilrajoo.kansho.websource.ShowKind
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate

// KANSHO -->
/** TMDB trending/popular titles for websites that have no such pages of their own. Off without a TMDB key. */
class TmdbListFallback : ListFallback {
    private val repo: TmdbRepository get() = Injekt.get()

    override val available: Boolean get() = repo.enabled

    override val englishOnly: Boolean get() = repo.englishSitesOnly

    private fun List<TmdbHit>.wanted() = if (englishOnly) filter { it.originalLanguage == "en" } else this

    override suspend fun titles(kind: FallbackKind, page: Int): List<String> {
        val client = repo.client() ?: return emptyList()
        val hits = when (kind) {
            FallbackKind.Trending -> client.trending(page)
            FallbackKind.Popular -> client.popular(page)
        }
        return hits.wanted().map { it.title }.distinct()
    }

    /** What TMDB has under a title. */
    private class Known(val poster: String?, val english: Boolean?)

    private val known = java.util.concurrent.ConcurrentHashMap<String, Known>()

    private suspend fun lookUp(title: String): Known? {
        val key = norm(title)
        if (key.isEmpty()) return null
        known[key]?.let { return it }
        val client = repo.client() ?: return null
        val hits = runCatching { client.search(title) }.getOrNull() ?: return null
        val same = hits.filter { norm(it.title) == key || norm(it.originalTitle.orEmpty()) == key }
        // Two titles can share a name: it stays when either is English.
        val english = if (same.isEmpty()) null else same.any { it.originalLanguage == "en" }
        return Known(TmdbImages.poster(same.firstOrNull()?.posterPath), english).also { known[key] = it }
    }

    override suspend fun isEnglish(title: String): Boolean? = lookUp(title)?.english

    override suspend fun poster(title: String): String? = lookUp(title)?.poster

    // ---- sites that address titles by TMDB id ----

    private fun type(kind: ShowKind) = if (kind == ShowKind.Tv) MediaType.Tv else MediaType.Movie

    private fun TmdbHit.toCatalog() =
        CatalogTitle(id, if (type == MediaType.Tv) ShowKind.Tv else ShowKind.Movie, title, year, TmdbImages.poster(posterPath))

    override suspend fun catalog(kind: ShowKind, page: Int, sort: CatalogSort, genre: String?): CatalogPage? {
        val client = repo.client() ?: return null
        val genreId = genre?.let { CatalogGenres.id(kind, it) ?: return CatalogPage(emptyList(), false) }
        val type = type(kind)
        val date = if (kind == ShowKind.Tv) "first_air_date" else "primary_release_date"
        val params = buildMap {
            put(
                "sort_by",
                when (sort) {
                    CatalogSort.Popular -> "popularity.desc"
                    CatalogSort.TopRated -> "vote_average.desc"
                    CatalogSort.Newest -> "$date.desc"
                },
            )
            // Only what is out, and not the empty entries TMDB gets every day.
            put("$date.lte", LocalDate.now().toString())
            put("vote_count.gte", if (sort == CatalogSort.TopRated) "200" else "5")
            // News and talk shows, which would fill the first pages.
            if (kind == ShowKind.Tv) put("without_genres", "10763,10767")
            genreId?.let { put("with_genres", it.toString()) }
            if (englishOnly) put("with_original_language", "en")
        }
        val hits = client.discover(DiscoverRequest("discover/${type.path}", params, type), page)
        return CatalogPage(hits.map { it.toCatalog() }, hits.size >= PAGE_SIZE)
    }

    override suspend fun find(query: String): List<CatalogTitle> {
        val key = norm(query)
        return repo.client()?.search(query).orEmpty().wanted()
            .sortedWith(compareByDescending<TmdbHit> { norm(it.title) == key }.thenByDescending { it.popularity })
            .map { it.toCatalog() }
    }

    override suspend fun namesOf(id: Long, kind: ShowKind): List<String> =
        listOfNotNull(repo.client()?.details(id, type(kind))?.title?.takeIf { it.isNotBlank() })

    override suspend fun episodes(id: Long): List<CatalogEpisode> {
        val client = repo.client() ?: return emptyList()
        val today = LocalDate.now().toString()
        val gate = Semaphore(4)
        val seasons = coroutineScope {
            client.details(id, MediaType.Tv).seasons.filter { it.number > 0 }
                .map { s -> async { gate.withPermit { client.season(id, s.number) } } }.awaitAll()
        }
        return seasons.flatMap { s ->
            s.episodes.filter { e -> !e.airDate.isNullOrBlank() && e.airDate.orEmpty() <= today }
                .map { CatalogEpisode(s.number, it.number, it.name) }
        }
    }

    private companion object {
        const val PAGE_SIZE = 20
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
}
// <-- KANSHO
