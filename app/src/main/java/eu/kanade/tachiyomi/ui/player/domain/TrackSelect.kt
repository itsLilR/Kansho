package eu.kanade.tachiyomi.ui.player.domain

import androidx.core.os.LocaleListCompat
import dev.lilrajoo.kansho.player.OnlineSubtitle
import eu.kanade.domain.anime.interactor.effectiveLanguages
import eu.kanade.domain.anime.interactor.rememberableLanguage
import eu.kanade.presentation.util.parseCommaSeparatedList
import eu.kanade.tachiyomi.ui.player.VideoTrack
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Locale
import java.util.MissingResourceException

class TrackSelect(
    private val subtitlePreferences: SubtitlePreferences = Injekt.get(),
    private val audioPreferences: AudioPreferences = Injekt.get(),
) {
    fun getPreferredTrackIndex(
        tracks: List<VideoTrack>,
        subtitle: Boolean = true,
        // KANSHO -->
        seriesLang: String? = null,
        // <-- KANSHO
    ): VideoTrack? {
        // KANSHO -->
        val prefLangs = effectiveLanguages(
            seriesLang,
            if (subtitle) {
                subtitlePreferences.preferredSubLanguages().get()
            } else {
                audioPreferences.preferredAudioLanguages().get()
            },
        ).parseCommaSeparatedList()
        // <-- KANSHO

        val whitelist = if (subtitle) {
            subtitlePreferences.subtitleWhitelist().get()
        } else {
            ""
        }.parseCommaSeparatedList()

        val blacklist = if (subtitle) {
            subtitlePreferences.subtitleBlacklist().get()
        } else {
            ""
        }.parseCommaSeparatedList()

        val locales = prefLangs.map(::Locale).ifEmpty {
            // KANSHO: subtitles are English unless something else is chosen
            listOf(if (subtitle) Locale.ENGLISH else LocaleListCompat.getDefault()[0]!!)
        }

        val chosenLocale = locales.firstOrNull { locale ->
            tracks.any { t -> containsLang(t, locale) }
        }

        // ANK -->
        val filtered = tracks.asSequence()
            .filterNot { track ->
                blacklist.any { track.title.contains(it, true) }
            }
            .filter { track ->
                chosenLocale?.let { containsLang(track, it) } ?: true
            }

        whitelist.forEach { w ->
            filtered.firstOrNull { track ->
                track.title.contains(w, true)
            }?.let { return it }
        }

        // KANSHO --> no subtitle rather than one in a language nobody asked for
        if (subtitle && chosenLocale == null) return filtered.firstOrNull { !namesLanguage(it) }
        // <-- KANSHO
        return filtered.firstOrNull()
        // ANK <--
    }

    // KANSHO -->
    /** Whether the track says which language it is in. */
    private fun namesLanguage(track: VideoTrack): Boolean =
        rememberableLanguage(track.lang) != null ||
            "${track.title} ${track.lang}".lowercase().split(Regex("[^\\p{L}\\p{M}]+")).any { it in languageNames }

    private val languageNames by lazy {
        Locale.getISOLanguages().flatMapTo(HashSet()) {
            val locale = Locale.forLanguageTag(it)
            listOf(locale.getDisplayLanguage(Locale.ENGLISH), locale.getDisplayLanguage(locale))
                .map(String::lowercase).filter { name -> name.length > 2 && name != it }
        }
    }

    // <-- KANSHO

    private fun containsLang(track: VideoTrack, locale: Locale): Boolean {
        // ANK -->
        try {
            // ANK <--
            val localName = locale.getDisplayName(locale)
            val englishName = locale.getDisplayName(Locale.ENGLISH).substringBefore(" (")
            // ANK -->
            // The ISO-639-2 code is matched as a prefix, since sources commonly glue it to
            // another word ("engsub"), while the two-letter code needs both boundaries so it
            // doesn't match inside an unrelated one.
            // KANSHO --> not before another word: "en español" isn't English
            val short = OnlineSubtitle.shortCode(locale.language)
            val langRegex = Regex("""\b${locale.isO3Language}|\b$short\b(?!\s+\p{L})""", RegexOption.IGNORE_CASE)
            // <-- KANSHO
            // ANK <--
            val trackTitle = track.title

            return trackTitle.contains(localName, true) ||
                trackTitle.contains(englishName, true) ||
                track.lang.let { langRegex.find(it) != null } ||
                OnlineSubtitle.isLanguage(track.lang, locale.language) // KANSHO: "en" is "eng", "fre" is "fr"
            // ANK -->
        } catch (_: MissingResourceException) {
            return false
        }
        // ANK <--
    }
}
