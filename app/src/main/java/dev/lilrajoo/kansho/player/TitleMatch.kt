package dev.lilrajoo.kansho.player

import java.text.Normalizer

// KANSHO -->
/**
 * Tells whether two titles name the same show, without being fooled by punctuation, accents, "Season 2" against
 * "2nd Season" against "II", or romaji spelling of long vowels. Strict on purpose: another show's or another
 * season's subtitles are worse than none, so a different season marker or part never matches.
 */
object TitleMatch {
    /** [display] is the title without its season or part marker, [key] what titles are compared by. */
    data class Parsed(val display: String, val key: String, val season: Int?, val part: Int?, val full: String = key)

    private val SEASON_WORDS = Regex("""\b(?:season|s)\s*(\d{1,2})\b""")
    private val ORDINAL_SEASON = Regex("""\b(\d{1,2})(?:st|nd|rd|th)\s+season\b""")
    private val SPELLED = mapOf("second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5, "sixth" to 6)
    private val SPELLED_SEASON = Regex("""\b(second|third|fourth|fifth|sixth)\s+season\b""")
    private val PART = Regex("""\b(?:part|pt|cour)\s*(\d{1,2})\b""")
    private val ROMAN_END = Regex("""\s(ii|iii|iv|v|vi|vii|viii|ix|x)$""")
    private val DIGIT_END = Regex("""\s([2-9])$""")
    private val ROMAN = mapOf("ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9, "x" to 10)
    private val TV_END = Regex("""\s(?:tv|the animation|the series)$""")
    private val YEAR_END = Regex("""\s(?:19|20)\d{2}$""")

    /** Letters and digits only, lower case, accents and width variants folded. */
    private fun fold(title: String): String = Normalizer.normalize(title, Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace("&", " and ")
        .replace(Regex("[\u2018\u2019'`\u00b4\"]"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

    fun parse(title: String): Parsed {
        var text = fold(title)
        var season: Int? = null
        var part: Int? = null
        fun take(regex: Regex, into: (Int) -> Unit) {
            regex.find(text)?.let { m ->
                into(m.groupValues[1].let { it.toIntOrNull() ?: SPELLED.getValue(it) })
                text = text.removeRange(m.range).replace(Regex("\\s+"), " ").trim()
            }
        }
        text = text.replace(YEAR_END, "")
        text = text.replace(TV_END, "")
        val full = key(text)
        take(ORDINAL_SEASON) { season = it }
        if (season == null) take(SPELLED_SEASON) { season = it }
        if (season == null) take(SEASON_WORDS) { season = it }
        take(PART) { part = it }
        if (season == null && text.contains(' ')) {
            ROMAN_END.find(text)?.let { m ->
                season = ROMAN.getValue(m.groupValues[1])
                text = text.removeRange(m.range)
            } ?: DIGIT_END.find(text)?.let { m ->
                season = m.groupValues[1].toInt()
                text = text.removeRange(m.range)
            }
        }
        text = text.trim()
        // What is shown to search with is the original wording, minus the marker.
        val display = if (season == null && part == null) title.trim() else text
        return Parsed(display, key(text), season, part, full)
    }

    private val EXPLICIT = listOf(
        Regex("""(?i)\b(\d{1,2})(?:st|nd|rd|th)\s+season\b"""),
        Regex("""(?i)\b(second|third|fourth|fifth|sixth)\s+season\b"""),
        Regex("""(?i)\bseason\s*(\d{1,2})\b"""),
    )

    /** A season said in words ("Season 2", "2nd Season") and the title without it; a plain number at the end is not one. */
    fun explicitSeason(title: String): Pair<Int, String>? {
        for (regex in EXPLICIT) {
            val m = regex.find(title) ?: continue
            val number = m.groupValues[1].let { it.toIntOrNull() ?: SPELLED.getValue(it.lowercase()) }
            return number to title.removeRange(m.range).replace(Regex("\\s+"), " ").trim(' ', '-', ':', '–')
        }
        return null
    }

    /** No spaces, no leading "the", and the long vowels of romaji written "ou", "oo" or "uu" as one. */
    private fun key(folded: String): String = folded.removePrefix("the ").replace(" ", "")
        .replace("ou", "o").replace("oo", "o").replace("uu", "u")

    /** Whether the movie or show named [other] is the one named [wanted]. [season]: the one looked for, null for a movie. */
    fun same(wanted: String, other: String, season: Int?): Boolean {
        val a = parse(wanted)
        val b = parse(other)
        if (a.key.isEmpty()) return false
        // Titles that end in a number of their own ("Babylon 5") are the same whatever season is looked for.
        if (a.full == b.full && a.part == b.part) return true
        if (a.key != b.key || a.part != b.part) return false
        if (season == null) return a.season == b.season
        return (a.season == null || a.season == season) && (b.season == null || b.season == season)
    }
}
// <-- KANSHO
