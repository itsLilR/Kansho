package dev.lilrajoo.kansho.player

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore

// KANSHO -->
/** What the player remembers for one show and applies on its next episode. */
@Serializable
data class PlayerMemory(
    val audio: String? = null,
    val sub: String? = null,
    val subOff: Boolean = false,
    val speed: Float? = null,
) {
    val isEmpty get() = audio == null && sub == null && !subOff && speed == null
}

/** Per-show audio language, subtitle language (or off) and speed, kept as JSON in a preference so it is backed up with settings. */
class PlayerMemoryPreferences(store: PreferenceStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val pref = store.getString("kansho_player_memory", "")

    private fun all(): Map<Long, PlayerMemory> = runCatching {
        json.decodeFromString<Map<Long, PlayerMemory>>(pref.get().ifEmpty { "{}" })
    }.getOrDefault(emptyMap())

    fun get(animeId: Long): PlayerMemory = all()[animeId] ?: PlayerMemory()

    @Synchronized
    fun update(animeId: Long, change: (PlayerMemory) -> PlayerMemory) {
        val map = all().toMutableMap()
        val next = change(map[animeId] ?: PlayerMemory())
        if (next.isEmpty) map.remove(animeId) else map[animeId] = next
        pref.set(json.encodeToString(map))
    }
}
// <-- KANSHO
