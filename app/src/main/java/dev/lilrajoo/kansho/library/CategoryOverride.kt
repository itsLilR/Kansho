package dev.lilrajoo.kansho.library

import tachiyomi.domain.category.interactor.CreateCategoryWithName
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories

// KANSHO -->
/**
 * Manual "Move to Anime / Anime movies / TV shows / Movies". The choice is stored on the entry, so
 * [AutoCategorizer] never moves the show again, and it is part of backups.
 */
class CategoryOverride(
    private val entries: KanshoEntryRepository,
    private val getCategories: GetCategories,
    private val createCategory: CreateCategoryWithName,
    private val setMangaCategories: SetMangaCategories,
) {
    suspend fun move(animeIds: List<Long>, kind: ShowKind) {
        val ids = ensureKindCategories(getCategories, createCategory)
        val target = ids[kind] ?: return
        val kindIds = ids.values.toSet()
        for (id in animeIds) {
            val current = getCategories.await(id).map { it.id }
            setMangaCategories.await(id, (current.filter { it !in kindIds } + target).distinct().filter { it != 0L })
            entries.setCategoryOverride(id, kind.name)
            entries.markAutoDone(id)
        }
    }
}
// <-- KANSHO
