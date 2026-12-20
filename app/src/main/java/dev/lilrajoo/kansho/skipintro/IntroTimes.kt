package dev.lilrajoo.kansho.skipintro

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore

// KANSHO -->
/** Seconds into the episode. A show (or a season, which is its own entry) shares one set of times across episodes. */
@Serializable
data class IntroTimes(
    val introStart: Int? = null,
    val introEnd: Int? = null,
    val outroStart: Int? = null,
    val outroEnd: Int? = null,
    val auto: Boolean = false,
) {
    val hasTimes: Boolean get() = introStart != null || introEnd != null || outroStart != null || outroEnd != null
}

enum class SkipKind { Intro, Outro }

/** A "Skip" button that should be on screen right now: jump to [end]. */
data class SkipWindow(val kind: SkipKind, val start: Int, val end: Int)

object SkipPicker {
    const val BUTTON_SECONDS = 8

    /** The window whose start was reached within the last [BUTTON_SECONDS] seconds and whose end is still ahead. */
    fun pick(times: IntroTimes, position: Int): SkipWindow? {
        val intro = window(SkipKind.Intro, times.introStart, times.introEnd, position)
        return intro ?: window(SkipKind.Outro, times.outroStart, times.outroEnd, position)
    }

    private fun window(kind: SkipKind, start: Int?, end: Int?, position: Int): SkipWindow? {
        if (start == null || end == null || end <= start) return null
        return if (position >= start && position < start + BUTTON_SECONDS && position < end) {
            SkipWindow(kind, start, end)
        } else {
            null
        }
    }
}

/** Manual intro/outro times, one JSON preference so they travel with app-settings backups. */
class SkipIntroPreferences(private val store: PreferenceStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val pref = store.getString("kansho_intro_times", "")

    private fun all(): Map<Long, IntroTimes> = runCatching {
        json.decodeFromString<Map<Long, IntroTimes>>(pref.get().ifEmpty { "{}" })
    }.getOrDefault(emptyMap())

    fun get(animeId: Long): IntroTimes = all()[animeId] ?: IntroTimes()

    fun update(animeId: Long, change: (IntroTimes) -> IntroTimes): IntroTimes {
        val map = all().toMutableMap()
        val next = change(map[animeId] ?: IntroTimes())
        if (next.hasTimes || next.auto) map[animeId] = next else map.remove(animeId)
        pref.set(json.encodeToString(map))
        return next
    }

    fun clear(animeId: Long) {
        val map = all().toMutableMap()
        if (map.remove(animeId) != null) pref.set(json.encodeToString(map))
    }
}
// <-- KANSHO
