package dev.lilrajoo.kansho.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// KANSHO -->
/** Fits subtitle files to one video of [length] seconds, whose loudness from a given second on comes from [sound]. */
class SubtitleMatcher(private val length: Double, private val sound: suspend (Double) -> FloatArray?) {
    private val heard = ArrayList<Double>()

    private fun start(at: Double) = max(0.0, min(at, length - SubtitleSync.WINDOW_SECONDS))

    /** The file that fits best around [at], the place being watched, or else halfway. Null when none clearly does. */
    suspend fun best(files: List<File>, at: Double): Pair<File, SubtitleSync.Fit>? = withContext(Dispatchers.Default) {
        val lines = files.map { it to SubtitleSync.cues(it.readText()) }
        for (from in listOf(start(at), start(length / 2)).distinct()) {
            val loudness = sound(from) ?: return@withContext null
            heard += from
            val best = lines.mapNotNull { (file, cues) -> SubtitleSync.fit(loudness, from, cues)?.let { file to it } }
                .maxByOrNull { it.second.margin }
            logcat(LogPriority.INFO) { "Subtitle timing: ${files.size} files at ${from.toInt()} s, best ${best?.second}" }
            if (best != null) return@withContext best
        }
        null
    }

    /** Listens in on the rest of the video too, since a cut moves everything after it. Returns [first] and what was added. */
    suspend fun rest(file: File, first: SubtitleSync.Fit): List<SubtitleSync.Fit> = withContext(Dispatchers.Default) {
        val cues = SubtitleSync.cues(file.readText())
        val fits = arrayListOf(first)
        for (from in listOf(start(0.0), start(length / 2), start(length * 0.85))) {
            if (heard.any { abs(it - from) < SubtitleSync.WINDOW_SECONDS * 0.75 }) continue
            val loudness = sound(from) ?: break
            heard += from
            SubtitleSync.fit(loudness, from, cues, first.ratio)?.let { fits += it }
        }
        fits
    }

    companion object {
        /** Writes a corrected copy of [file] next to it. */
        fun corrected(file: File, fits: List<SubtitleSync.Fit>): File =
            File(file.parentFile, "${file.nameWithoutExtension}-timed-${fits.size}.${file.extension}")
                .apply { writeText(SubtitleSync.apply(file.readText(), fits)) }
    }
}
// <-- KANSHO
