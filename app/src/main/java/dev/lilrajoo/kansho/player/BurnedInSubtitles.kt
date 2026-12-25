package dev.lilrajoo.kansho.player

import dev.lilrajoo.kansho.library.ShowKind

// KANSHO -->
/**
 * Anime that comes with no subtitle track usually has them drawn into the picture, which the app can't see.
 * Looking some up would show two sets on top of each other, so those are left to the user to add.
 */
object BurnedInSubtitles {
    fun likely(
        /** Inside the video or offered beside it, in any language. */
        hasSubtitleTracks: Boolean,
        /** The user picked a subtitle language for this show before, so they do want them looked up. */
        askedBefore: Boolean,
        categories: List<String>,
        genres: List<String>,
        audioLanguages: List<String>,
        /** From an installed extension, which are anime sources as a rule. Websites the user added are not. */
        fromExtension: Boolean,
        /** Title and address of the web page a browser video came from. */
        page: String,
    ): Boolean {
        if (hasSubtitleTracks || askedBefore) return false
        fun inAny(vararg kinds: ShowKind) = categories.any { c -> kinds.any { it.categoryName.equals(c, ignoreCase = true) } }
        // The library's own sorting knows best.
        if (inAny(ShowKind.Anime, ShowKind.AnimeMovies)) return true
        if (inAny(ShowKind.Tv, ShowKind.Movies)) return false
        return fromExtension ||
            genres.any { it.trim().equals("anime", ignoreCase = true) } ||
            audioLanguages.any { it.lowercase() in JAPANESE } ||
            page.contains("anime", ignoreCase = true)
    }

    private val JAPANESE = setOf("ja", "jpn", "jp", "japanese")
}
// <-- KANSHO
