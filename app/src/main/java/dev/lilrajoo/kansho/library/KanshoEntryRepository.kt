package dev.lilrajoo.kansho.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import tachiyomi.data.DatabaseHandler

// KANSHO -->
/** User rating: 0 none, -1 Not for me, 1 Like, 2 Love. */
data class KanshoEntry(val animeId: Long, val autoDone: Boolean, val pinned: Boolean, val rating: Int, val categoryOverride: String? = null)

class KanshoEntryRepository(private val handler: DatabaseHandler) {
    // KANSHO -->
    fun subscribeNotify(animeId: Long): Flow<Boolean> =
        handler.subscribeToOneOrNull { kansho_entryQueries.getNotify(animeId) }.map { it == 1L }

    suspend fun setNotify(animeId: Long, on: Boolean) = handler.await {
        kansho_entryQueries.ensure(animeId)
        kansho_entryQueries.setNotify(if (on) 1 else 0, animeId)
    }

    suspend fun notifyIds(): Set<Long> = handler.awaitList { kansho_entryQueries.notifyIds() }.toSet()
    // <-- KANSHO

    fun subscribeAll(): Flow<Map<Long, KanshoEntry>> =
        handler.subscribeToList { kansho_entryQueries.getAll(::map) }.map { list -> list.associateBy { it.animeId } }

    fun subscribe(animeId: Long): Flow<KanshoEntry> =
        handler.subscribeToList { kansho_entryQueries.get(animeId, ::map) }
            .map { it.firstOrNull() ?: KanshoEntry(animeId, false, false, 0) }

    suspend fun setPinned(animeId: Long, pinned: Boolean) = handler.await {
        kansho_entryQueries.ensure(animeId)
        kansho_entryQueries.setPinned(if (pinned) 1 else 0, animeId)
    }

    suspend fun setRating(animeId: Long, rating: Int) = handler.await {
        kansho_entryQueries.ensure(animeId)
        kansho_entryQueries.setRating(rating.toLong(), animeId)
    }

    suspend fun setCategoryOverride(animeId: Long, kind: String?) = handler.await {
        kansho_entryQueries.ensure(animeId)
        kansho_entryQueries.setCategoryOverride(kind, animeId)
    }

    suspend fun markAutoDone(animeId: Long) = handler.await {
        kansho_entryQueries.ensure(animeId)
        kansho_entryQueries.setAutoDone(animeId)
    }

    private fun map(id: Long, auto: Long, pinned: Long, rating: Long, override: String?) =
        KanshoEntry(id, auto != 0L, pinned != 0L, rating.toInt(), override)
}
// <-- KANSHO
