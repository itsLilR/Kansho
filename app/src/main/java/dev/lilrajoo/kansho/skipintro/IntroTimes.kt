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

enum class SkipKind { Recap, Intro, Outro }

/** A part of the episode that can be skipped by jumping to [end]. */
data class SkipWindow(val kind: SkipKind, val start: Int, val end: Int) {
    /** Just reached: the button shows by itself. Later in the window it only shows together with the controls. */
    fun isFresh(position: Int) = position in start until start + SkipPicker.BUTTON_SECONDS
}

object SkipPicker {
    const val BUTTON_SECONDS = 8

    /** What you marked yourself, and for the parts you didn't mark, what was found online. */
    fun windows(marked: IntroTimes, online: List<SkipWindow>): List<SkipWindow> {
        val own = listOfNotNull(
            window(SkipKind.Intro, marked.introStart, marked.introEnd),
            window(SkipKind.Outro, marked.outroStart, marked.outroEnd),
        )
        return own + online.filter { o -> own.none { it.kind == o.kind } }
    }

    fun pick(windows: List<SkipWindow>, position: Int): SkipWindow? =
        windows.firstOrNull { position >= it.start && position < it.end }

    private fun window(kind: SkipKind, start: Int?, end: Int?): SkipWindow? =
        if (start == null || end == null || end <= start) null else SkipWindow(kind, start, end)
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
