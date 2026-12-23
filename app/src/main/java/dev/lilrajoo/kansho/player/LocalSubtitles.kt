package dev.lilrajoo.kansho.player

import java.io.File

// KANSHO -->
/** Which subtitles of the player can be read back as a file of their own, to match their timing to the sound. */
object LocalSubtitles {
    /**
     * [external] and [filename] are what the player says about a track of its own list. Subtitles inside the video file
     * are not a file of their own, and an "fd://" address can only be read once, so only what was added here ([known]) or
     * what sits at a plain path counts.
     */
    fun readable(external: Boolean?, filename: String?, known: Set<String>): Boolean {
        if (external != true || filename.isNullOrBlank()) return false
        if (filename in known) return true
        return File(filename).let { it.isAbsolute && it.isFile }
    }

    /** True when the timing of a corrected [fit] is worth showing again: it moves lines by more than a fifth of a second. */
    fun changes(fit: SubtitleSync.Fit): Boolean = fit.ratio != 1.0 || kotlin.math.abs(fit.shift) > 0.2
}
// <-- KANSHO
