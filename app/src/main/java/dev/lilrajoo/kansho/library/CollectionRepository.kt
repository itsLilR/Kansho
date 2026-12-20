package dev.lilrajoo.kansho.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import tachiyomi.data.DatabaseHandler

// KANSHO -->
data class KanshoCollection(val id: Long, val name: String)

class CollectionRepository(private val handler: DatabaseHandler) {

    fun subscribeCollections(): Flow<List<KanshoCollection>> =
        handler.subscribeToList { kansho_collectionQueries.getCollections(::KanshoCollection) }

    /** anime id -> ids of the collections it is in. */
    fun subscribeMemberships(): Flow<Map<Long, Set<Long>>> =
        handler.subscribeToList { kansho_collectionQueries.getMemberships { c, a -> a to c } }
            .map { rows -> rows.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() } }

    fun subscribeFor(animeId: Long): Flow<Set<Long>> =
        handler.subscribeToList { kansho_collectionQueries.getCollectionsForAnime(animeId) }.map { it.toSet() }

    suspend fun create(name: String): Long? {
        val clean = name.trim().takeIf { it.isNotEmpty() } ?: return null
        return handler.await {
            kansho_collectionQueries.insertCollection(clean)
            kansho_collectionQueries.collectionIdByName(clean).executeAsOneOrNull()
        }
    }

    suspend fun delete(id: Long) = handler.await { kansho_collectionQueries.deleteCollection(id) }

    suspend fun setMember(collectionId: Long, animeId: Long, member: Boolean) = handler.await {
        if (member) {
            kansho_collectionQueries.addEntry(collectionId, animeId)
        } else {
            kansho_collectionQueries.removeEntry(collectionId, animeId)
        }
    }
}
// <-- KANSHO
