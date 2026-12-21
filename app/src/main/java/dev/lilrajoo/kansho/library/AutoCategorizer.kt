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
    private val preferenceStore: tachiyomi.core.common.preference.PreferenceStore,
) {
    suspend fun run() {
        resortOnce()
        val done = entries.subscribeAll().first().filterValues { it.autoDone || it.categoryOverride != null }.keys
        val pending = getLibraryManga.await().filter { it.manga.id !in done }
        if (pending.isEmpty()) return
        val ids = ensureCategories()
        for (item in pending) {
            try {
                // Null = TMDB is linked but unreachable right now; try again next launch rather than guess for good.
                val kind = LibraryCategorizer.classify(hints(item) ?: continue)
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

    /**
     * One-time: split anime films out of "Anime" into "Anime movies". Only entries still sitting in exactly
     * the category the old categoriser would have chosen are moved; a manual change is left alone.
     */
    private suspend fun resortOnce() {
        val flag = preferenceStore.getBoolean("kansho_four_categories_done", false)
        if (flag.get()) return
        val done = entries.subscribeAll().first().filterValues { it.autoDone && it.categoryOverride == null }.keys
        val library = getLibraryManga.await().filter { it.manga.id in done }
        if (library.isEmpty()) {
            flag.set(true)
            return
        }
        val ids = ensureCategories()
        val autoIds = ids.values.toSet()
        for (item in library) {
            try {
                val kind = LibraryCategorizer.classify(hints(item) ?: continue)
                val current = item.categories.filter { it in autoIds }
                val legacyId = ids[LibraryCategorizer.legacy(kind)] ?: continue
                val targetId = ids[kind] ?: continue
                if (targetId != legacyId && current == listOf(legacyId)) {
                    setMangaCategories.await(item.manga.id, (item.categories - legacyId + targetId).distinct().filter { it != 0L })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        flag.set(true)
    }

    private suspend fun ensureCategories() = ensureKindCategories(getCategories, createCategory)

    private suspend fun hints(item: LibraryManga): CategorizerHints? {
        val base = CategorizerHints(sourceGenres = item.manga.genre.orEmpty(), episodeCount = item.totalChapters)
        val link = tmdb.link(item.manga.id) ?: return base
        val client = tmdb.client() ?: return base
        val details = try {
            client.details(link.tmdbId, link.type)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        return base.copy(
            tmdbIsMovie = link.type == MediaType.Movie,
            tmdbGenres = details.genres,
            originJapan = LibraryCategorizer.originJapan(details.originCountry),
        )
    }
}

/** Creates any missing Anime / Anime movies / TV shows / Movies category and returns their ids. */
suspend fun ensureKindCategories(getCategories: GetCategories, createCategory: CreateCategoryWithName): Map<ShowKind, Long> {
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
// <-- KANSHO
