package dev.lilrajoo.kansho.tmdb

import java.util.concurrent.ConcurrentHashMap

// KANSHO -->
/**
 * In-memory answers for "next episode of this entry", so a library cover that scrolls back into view doesn't
 * hit the database (link + cache row) and maybe the network again. A cached "nothing" is kept as well.
 */
class NextEpisodeMemo(
    private val ttlMs: Long = 10 * 60 * 1000L,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Entry(val value: NextEpisode?, val at: Long)

    private val map = ConcurrentHashMap<Long, Entry>()

    /** Null: unknown or expired. Otherwise a [Hit], whose value may itself be null. */
    fun peek(animeId: Long): Hit? {
        val e = map[animeId] ?: return null
        if (now() - e.at >= ttlMs) {
            map.remove(animeId, e)
            return null
        }
        return Hit(e.value)
    }

    fun put(animeId: Long, value: NextEpisode?) {
        map[animeId] = Entry(value, now())
    }

    fun remove(animeId: Long) {
        map.remove(animeId)
    }

    class Hit(val value: NextEpisode?)
}
// <-- KANSHO
