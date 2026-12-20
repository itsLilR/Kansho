package dev.lilrajoo.kansho.tmdb

// KANSHO -->
object TmdbMatcher {
    private val yearRegex = Regex("""[(\[]?\b((?:19|20)\d{2})\b[)\]]?""")

    /** Splits a trailing "(2019)" off a title. */
    fun splitYear(raw: String): Pair<String, Int?> {
        val m = yearRegex.findAll(raw.trim()).lastOrNull()
        if (m == null || m.range.last != raw.trim().lastIndex) return raw.trim() to null
        val title = raw.trim().removeRange(m.range).trim().trimEnd('-', ':', ' ')
        return (title.ifEmpty { raw.trim() }) to m.groupValues[1].toInt()
    }

    fun normalise(s: String): String =
        s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** 0..1 title similarity; exact normalised match is 1. */
    fun titleScore(query: String, hit: TmdbHit): Double {
        val q = normalise(query)
        if (q.isEmpty()) return 0.0
        return listOfNotNull(hit.title, hit.originalTitle).maxOf { c ->
            val n = normalise(c)
            when {
                n == q -> 1.0
                n.isEmpty() -> 0.0
                else -> {
                    val a = n.split(' ').toSet()
                    val b = q.split(' ').toSet()
                    a.intersect(b).size.toDouble() / a.union(b).size
                }
            }
        }
    }

    /** Hits ordered best first, using title similarity, year agreement and popularity as a tiebreak. */
    fun rank(rawTitle: String, hits: List<TmdbHit>, yearHint: Int? = null): List<TmdbHit> {
        val (title, parsedYear) = splitYear(rawTitle)
        val year = yearHint ?: parsedYear
        return hits.sortedByDescending { score(title, year, it) }
    }

    private fun score(title: String, year: Int?, hit: TmdbHit): Double {
        var s = titleScore(title, hit)
        if (year != null && hit.year != null) {
            s += if (hit.year == year) {
                0.5
            } else if (kotlin.math.abs(hit.year - year) == 1) {
                0.2
            } else {
                -0.3
            }
        }
        return s + (hit.popularity.coerceAtMost(100.0) / 1000.0)
    }

    /**
     * Auto-match only when the answer is unambiguous: the top hit matches the title exactly and no other
     * hit does (or the year breaks the tie). Otherwise null and the user is asked.
     */
    fun confidentMatch(rawTitle: String, hits: List<TmdbHit>, yearHint: Int? = null): TmdbHit? {
        val (title, parsedYear) = splitYear(rawTitle)
        val year = yearHint ?: parsedYear
        val exact = hits.filter { titleScore(title, it) >= 1.0 }
        if (exact.size == 1) {
            val hit = exact.first()
            return if (year == null || hit.year == null || kotlin.math.abs(hit.year - year) <= 1) hit else null
        }
        if (exact.size > 1 && year != null) {
            return exact.singleOrNull { it.year == year }
        }
        return null
    }
}
// <-- KANSHO
