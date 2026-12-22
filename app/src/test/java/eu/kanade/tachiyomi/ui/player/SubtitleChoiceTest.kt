package eu.kanade.tachiyomi.ui.player

import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.sortedSubtitles
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.subtitleLabel
import eu.kanade.tachiyomi.ui.player.controls.holdSpeed
import eu.kanade.tachiyomi.ui.player.domain.TrackSelect
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class SubtitleChoiceTest {
    private val preferences = SubtitlePreferences(InMemoryPreferenceStore())
    private val select = TrackSelect(preferences, AudioPreferences(InMemoryPreferenceStore()))

    private fun inside(id: Int, title: String?, lang: String?) = VideoTrack.Internal(TrackNode(id, "sub", title = title, lang = lang))
    private fun file(name: String) = VideoTrack.External(Track("https://example.org/$name", name), 0)

    @Test
    fun `english is chosen however the track says it`() {
        listOf(inside(2, null, "en"), inside(2, null, "eng"), inside(2, null, "en-US"), inside(2, "English", null), file("English")).forEach {
            assertEquals(it, select.getPreferredTrackIndex(listOf(inside(1, "Arabic", "ar"), it, inside(3, "French", "fr"))))
        }
    }

    @Test
    fun `a language picked for the show wins over english`() {
        val french = inside(3, "French", "fr")
        assertEquals(french, select.getPreferredTrackIndex(listOf(inside(1, "English", "en"), french), seriesLang = "fr"))
        val old = inside(3, null, "fre")
        assertEquals(old, select.getPreferredTrackIndex(listOf(inside(1, "English", "en"), old), seriesLang = "fr"))
    }

    @Test
    fun `without english nothing foreign is shown, but an unnamed track is`() {
        val foreign = listOf(inside(1, "Arabic", "ar"), inside(2, null, "fre"), file("Spanish - Latin America"), file("Subtítulos en español"))
        assertNull(select.getPreferredTrackIndex(foreign))
        val unnamed = inside(4, null, null)
        assertEquals(unnamed, select.getPreferredTrackIndex(foreign + unnamed))
    }

    @Test
    fun `the list runs from a to z`() {
        val tracks = listOf(inside(1, null, null), file("Spanish"), inside(2, "english", "en"), inside(3, null, "de"), file("Arabic"))
        assertEquals(listOf("Arabic", "english (en)", "German", "Spanish", null), sortedSubtitles(tracks).map(::subtitleLabel))
    }

    @Test
    fun `holding speeds up`() {
        assertEquals(1.5f, holdSpeed(1f))
        assertEquals(2.5f, holdSpeed(2f))
    }
}
