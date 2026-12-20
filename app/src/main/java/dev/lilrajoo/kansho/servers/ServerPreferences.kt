package dev.lilrajoo.kansho.servers

import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.data.DatabaseHandler

// KANSHO -->
/**
 * Per-website server order (app preferences, so it travels with backups) and the per-series choice (database).
 */
class ServerPreferences(
    private val store: PreferenceStore,
    private val handler: DatabaseHandler,
) {
    fun orderPref(sourceId: Long) = store.getString("kansho_server_order_$sourceId", "")

    fun order(sourceId: Long): List<String> = ServerOrder.decode(orderPref(sourceId).get())

    fun setOrder(sourceId: Long, order: List<String>) = orderPref(sourceId).set(ServerOrder.encode(order))

    /** Server names this site has actually offered, collected as episodes are played. */
    fun seen(sourceId: Long): List<String> = ServerOrder.decode(store.getString("kansho_server_seen_$sourceId", "").get())

    fun recordSeen(sourceId: Long, names: Collection<String>) {
        val have = seen(sourceId)
        val add = names.map { it.trim() }.filter { n -> n.isNotEmpty() && have.none { it.equals(n, true) } }.distinct()
        if (add.isNotEmpty()) store.getString("kansho_server_seen_$sourceId", "").set(ServerOrder.encode(have + add))
    }

    suspend fun remembered(animeId: Long): String? =
        handler.awaitOneOrNull { kansho_entryQueries.getServer(animeId) }?.server

    suspend fun remember(animeId: Long, server: String) {
        handler.await {
            kansho_entryQueries.ensure(animeId)
            kansho_entryQueries.setServer(server, animeId)
        }
    }

    suspend fun ranking(sourceId: Long, animeId: Long) = ServerRanking(remembered(animeId), order(sourceId))

    companion object {
        /** The ranking for the episode now playing; read by [eu.kanade.tachiyomi.ui.player.loader.HosterLoader]. */
        @Volatile
        var active: ServerRanking? = null

        /** The website the episode now playing belongs to. */
        @Volatile
        var activeSource: Long = 0L
    }
}
// <-- KANSHO
