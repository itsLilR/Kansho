package eu.kanade.domain.anime.interactor

import tachiyomi.data.DatabaseHandler

// KANSHO -->
/** Audio/subtitle language the user last picked for one series. Null means "use the global default". */
data class SeriesLanguage(val audio: String?, val sub: String?)

class GetSeriesLanguage(private val handler: DatabaseHandler) {
    suspend fun await(animeId: Long): SeriesLanguage? {
        return handler.awaitOneOrNull {
            series_languageQueries.getByAnimeId(animeId) { audio, sub -> SeriesLanguage(audio, sub) }
        }
    }
}

class SetSeriesLanguage(private val handler: DatabaseHandler) {
    suspend fun audio(animeId: Long, lang: String) {
        handler.await { series_languageQueries.upsertAudio(animeId, lang) }
    }

    suspend fun sub(animeId: Long, lang: String) {
        handler.await { series_languageQueries.upsertSub(animeId, lang) }
    }
}

/**
 * The language list the track picker should use: the series' remembered choice when there is one,
 * otherwise the global comma-separated default. A remembered choice is tried first, with the
 * global list kept behind it so the series still gets a track if its language is missing in a file.
 */
fun effectiveLanguages(perSeries: String?, global: String): String {
    val remembered = perSeries?.trim().orEmpty()
    if (remembered.isEmpty()) return global
    val rest = global.split(',').map { it.trim() }.filter { it.isNotEmpty() && !it.equals(remembered, true) }
    return (listOf(remembered) + rest).joinToString(",")
}

/** Language code worth remembering for a track, or null when the track doesn't say. */
fun rememberableLanguage(trackLang: String): String? {
    val lang = trackLang.trim().lowercase()
    if (lang.isEmpty() || lang == "und" || lang == "unknown") return null
    if (lang.length in 2..3 && lang.all { it.isLetter() }) return lang
    val match = java.util.Locale.getAvailableLocales().firstOrNull {
        it.language.isNotEmpty() && it.getDisplayLanguage(java.util.Locale.ENGLISH).equals(lang, true)
    }
    return match?.language
}
// <-- KANSHO
