package dev.lilrajoo.kansho.library

import dev.lilrajoo.kansho.tmdb.MediaType
import dev.lilrajoo.kansho.tmdb.TmdbRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import tachiyomi.domain.category.interactor.CreateCategoryWithName
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga

// KANSHO -->
/** Puts each library entry into Anime / TV shows / Movies once; later manual changes are never overwritten. */
class AutoCategorizer(
    private val entries: KanshoEntryRepository,
    private val getLibraryManga: GetLibraryManga,
    private val getCategories: GetCategories,
    private val createCategory: CreateCategoryWithName,
    private val setMangaCategories: SetMangaCategories,
    private val tmdb: TmdbRepository,
) {
    suspend fun run() {
        val done = entries.subscribeAll().first().filterValues { it.autoDone }.keys
        val pending = getLibraryManga.await().filter { it.manga.id !in done }
        if (pending.isEmpty()) return
        val ids = ensureCategories()
        for (item in pending) {
            try {
                val kind = LibraryCategorizer.classify(hints(item))
                val target = ids[kind] ?: continue
                setMangaCategories.await(item.manga.id, (item.categories + target).distinct().filter { it != 0L })
                entries.markAutoDone(item.manga.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Retried on next launch.
            }
        }
    }

    private suspend fun ensureCategories(): Map<ShowKind, Long> {
        var all = getCategories.await()
        for (kind in ShowKind.entries) {
            if (all.none { it.name.equals(kind.categoryName, ignoreCase = true) }) {
                createCategory.await(kind.categoryName)
                all = getCategories.await()
            }
        }
        return ShowKind.entries.mapNotNull { k ->
            all.firstOrNull { it.name.equals(k.categoryName, ignoreCase = true) }?.let { k to it.id }
        }.toMap()
    }

    private suspend fun hints(item: LibraryManga): CategorizerHints {
        val base = CategorizerHints(sourceGenres = item.manga.genre.orEmpty(), episodeCount = item.totalChapters)
        val link = tmdb.link(item.manga.id) ?: return base
        val genres = try {
            tmdb.client()?.details(link.tmdbId, link.type)?.genres.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        return base.copy(tmdbIsMovie = link.type == MediaType.Movie, tmdbGenres = genres)
    }
}
// <-- KANSHO
