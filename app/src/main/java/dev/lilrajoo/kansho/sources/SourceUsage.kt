package dev.lilrajoo.kansho.sources

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore

// KANSHO -->
/** When each source was last opened (epoch millis), for the "My sources" list. One small JSON preference. */
class SourceUsage(store: PreferenceStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val pref = store.getString("kansho_source_last_used", "")

    fun all(): Map<Long, Long> = decode(pref.get())

    fun changes(): Flow<Map<Long, Long>> = pref.changes().map(::decode)

    fun touch(sourceId: Long, now: Long = System.currentTimeMillis()) {
        val map = all().toMutableMap()
        map[sourceId] = now
        // Keep it small: the oldest entries are the least useful.
        val kept = map.entries.sortedByDescending { it.value }.take(MAX_KEPT).associate { it.key to it.value }
        pref.set(json.encodeToString(kept))
    }

    private fun decode(raw: String): Map<Long, Long> =
        runCatching { json.decodeFromString<Map<Long, Long>>(raw.ifEmpty { "{}" }) }.getOrDefault(emptyMap())

    private companion object {
        const val MAX_KEPT = 200
    }
}

/** Pinned sources first (by name), then the rest by most recently used, then by name. */
object SourceOrdering {
    fun <T> split(
        items: List<T>,
        id: (T) -> Long,
        name: (T) -> String,
        pinned: (T) -> Boolean,
        lastUsed: Map<Long, Long>,
    ): Pair<List<T>, List<T>> {
        val byName = compareBy<T, String>(String.CASE_INSENSITIVE_ORDER) { name(it) }
        val (pins, rest) = items.partition(pinned)
        return pins.sortedWith(byName) to rest.sortedWith(
            compareByDescending<T> { lastUsed[id(it)] ?: 0L }.then(byName),
        )
    }
}
// <-- KANSHO
