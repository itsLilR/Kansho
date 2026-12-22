package dev.lilrajoo.kansho.websource

// KANSHO -->
/** Strips website decoration from titles: "Dune - SiteName", "Dune | SiteName", "Watch Dune Online Free". */
object TitleCleaner {
    private val separators = Regex("""\s+[|\-–—»·:]\s+|\s*[|»·]\s*""")
    private val siteWords = Regex(
        """(?i)\b(online|free|watch|watching|stream|streaming|download|full\s+movie|hd|movies?|tv\s+shows?|series|anime|cinema|flix|episodes?)\b""",
    )
    private val domainLike = Regex("""(?i)\b[a-z0-9-]+\.(com|net|org|io|tv|me|to|cc|co|app|site|xyz|ru|in|se|pw|ws|fm|live|top|info)\b""")
    private val watchPrefix = Regex("""(?i)^\s*(watch|stream|download)\s+""")
    private val onlineSuffix = Regex(
        """(?i)\s+((full\s+)?(movie|episode|series|show)s?\s+)?(online|streaming)(\s+(for\s+)?free)?(\s+(in\s+)?(hd|1080p|720p|english|eng\s*sub|sub|dub)(bed)?)*\s*$""",
    )
    private val freeSuffix = Regex("""(?i)\s+(for\s+)?free(\s+online)?\s*$""")
    private val englishSub = Regex("""(?i)\s+(english\s+)?(sub(bed)?|dub(bed)?)\s*$""")
    private val fullMovie = Regex("""(?i)\s+full\s+(movie|episode|series)\s*(in\s+hd)?\s*$""")
    private val inHd = Regex("""(?i)\s+in\s+(hd|1080p|720p)\s*$""")

    fun clean(raw: String, siteName: String? = null): String {
        val original = raw.trim().replace(Regex("\\s+"), " ")
        if (original.isEmpty()) return raw

        val matches = separators.findAll(original).toList()
        var title = original
        if (matches.isNotEmpty()) {
            // Split keeping the original separators so a surviving "Part - Part" stays intact.
            val parts = ArrayList<String>()
            val seps = ArrayList<String>()
            var last = 0
            for (m in matches) {
                parts += original.substring(last, m.range.first)
                seps += m.value
                last = m.range.last + 1
            }
            parts += original.substring(last)
            val site = siteName?.let(::norm)?.takeIf { it.length >= 2 }
            fun isSite(p: String): Boolean {
                val n = norm(p)
                return n.isNotEmpty() && ((site != null && (n.contains(site) || site.contains(n))) || domainLike.containsMatchIn(p))
            }
            var from = 0
            if (parts.size > 1 && isSite(parts[0])) from = 1
            // Everything from the first decoration onwards is site chrome ("Title - Watch Online Free | Site").
            val cut = (from + 1 until parts.size).firstOrNull { isSite(parts[it]) || decoration(parts[it]) } ?: parts.size
            if (cut > from) {
                title = buildString {
                    for (i in from until cut) {
                        if (i > from) append(seps[i - 1])
                        append(parts[i])
                    }
                }
            }
        }

        title = watchPrefix.replace(title, "")
        title = onlineSuffix.replace(title, "")
        title = freeSuffix.replace(title, "")
        title = fullMovie.replace(title, "")
        title = inHd.replace(title, "")
        title = englishSub.replace(title, "")
        title = title.trim().trim('-', '|', '–', '—', ':', ' ')
        return title.ifEmpty { original }
    }

    /** False when two titles have no word in common, such as a show and its site's slogan. */
    fun related(a: String, b: String): Boolean {
        fun words(s: String) = TitleAddress.slug(s).split('-').filter { it.isNotEmpty() }.toSet()
        val x = words(a)
        val y = words(b)
        return x.isEmpty() || y.isEmpty() || x.any { it in y }
    }

    private fun decoration(part: String): Boolean {
        val words = part.trim().split(' ').size
        return words <= 5 && siteWords.containsMatchIn(part)
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")
}
// <-- KANSHO
