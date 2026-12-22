package dev.lilrajoo.kansho.player

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

// KANSHO -->
/**
 * Lines a subtitle file up with the sound of the video: people are talking while a line is on screen and mostly not
 * between lines. Slides the lines along the loudness of the voice band and keeps the place where the two agree best.
 *
 * Measured on a full-length film with a dozen subtitle files found online: five minutes of sound put 93% of them within
 * a second of where they belong and none in a wrong place. With little talking there is less to go by, and what slipped
 * through there always claimed another speed, so that takes more ([ENOUGH_FOR_SPEED]).
 */
object SubtitleSync {
    const val SAMPLE_RATE = 8_000
    const val WINDOW_SECONDS = 300
    private const val PER_SECOND = 20
    private const val MAX_SHIFT = 60
    private const val ENOUGH = 0.05
    private const val ENOUGH_FOR_SPEED = 0.08

    /** Speeds a file can be off by, from being timed for another frame rate. */
    private val RATIOS = doubleArrayOf(1.0, 25 / 23.976, 23.976 / 25, 25 / 24.0, 24 / 25.0)
    private val TIMES = Regex("""((?:\d+:)?\d{1,2}:\d{2}[,.]\d{1,3})(\s*-->\s*)((?:\d+:)?\d{1,2}:\d{2}[,.]\d{1,3})""")

    data class Cue(val start: Double, val end: Double)

    /** Around [at] seconds into the video, a line written for time t belongs at t * [ratio] + [shift]. */
    data class Fit(val ratio: Double, val shift: Double, val at: Double, val margin: Double)

    fun cues(text: String): List<Cue> = TIMES.findAll(text).map { Cue(seconds(it.groupValues[1]), seconds(it.groupValues[3])) }.toList()

    private fun seconds(time: String) = time.replace(',', '.').split(':').fold(0.0) { sum, part -> sum * 60 + part.toDouble() }

    /** How loud each twentieth of a second is, against the ten seconds to either side. [pcm]: 16 bit mono at [SAMPLE_RATE]. */
    fun loudness(pcm: ByteArray): FloatArray {
        val perFrame = SAMPLE_RATE / PER_SECOND
        val samples = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val level = DoubleArray(samples.remaining() / perFrame) { f ->
            var sum = 0.0
            for (i in f * perFrame until (f + 1) * perFrame) sum += samples.get(i).toDouble().let { it * it }
            ln(1 + sum / perFrame)
        }
        val side = 10 * PER_SECOND
        val sums = runningSum(level.size) { level[it] }
        return FloatArray(level.size) { i ->
            val from = max(0, i - side)
            val to = min(level.size, i + side + 1)
            (level[i] - (sums[to] - sums[from]) / (to - from)).coerceIn(-3.0, 3.0).toFloat()
        }
    }

    /** Where the lines belong, judged by the sound that starts at [from] seconds; null when that isn't clear. [speed]: already known. */
    fun fit(loudness: FloatArray, from: Double, cues: List<Cue>, speed: Double? = null): Fit? {
        val ratios = speed?.let { doubleArrayOf(it) } ?: RATIOS
        val n = loudness.size
        if (n < 60 * PER_SECOND || cues.isEmpty()) return null
        val mean = loudness.average()
        val sound = DoubleArray(n) { loudness[it] - mean }
        val spread = sqrt(sound.sumOf { it * it } / n)
        if (spread < 1e-3) return null
        val reach = MAX_SHIFT * PER_SECOND
        val base = (from * PER_SECOND).roundToInt() - reach
        val middle = from + n / 2.0 / PER_SECOND
        val scores = ratios.map { ratio ->
            val shown = BooleanArray(n + 2 * reach)
            cues.forEach { c ->
                val a = (c.start * ratio * PER_SECOND).roundToInt() - base
                val b = (c.end * ratio * PER_SECOND).roundToInt() - base
                for (i in max(a, 0) until min(b, shown.size)) shown[i] = true
            }
            val sums = runningSum(shown.size) { if (shown[it]) 1.0 else 0.0 }
            DoubleArray(2 * reach + 1) { lag ->
                val part = (sums[lag + n] - sums[lag]) / n
                // Almost no lines, or nothing but lines: nothing to compare.
                if (part !in 0.05..0.97) return@DoubleArray 0.0
                var sum = 0.0
                for (i in 0 until n) if (shown[lag + i]) sum += sound[i]
                sum / (n * spread * sqrt(part * (1 - part)))
            }
        }
        fun shift(lag: Int) = (reach - lag).toDouble() / PER_SECOND
        val r = ratios.indices.maxBy { scores[it].max() }
        val lag = scores[r].indices.maxBy { scores[r][it] }
        // How much worse the best answer is that would put a different line on screen.
        fun lineAt(r: Int, lag: Int) = (middle - shift(lag)) / ratios[r]
        val here = lineAt(r, lag)
        val next = ratios.indices.maxOf { q -> scores[q].indices.maxOf { if (abs(lineAt(q, it) - here) > 2.5) scores[q][it] else 0.0 } }
        val margin = scores[r][lag] - next
        return Fit(ratios[r], shift(lag), middle, margin).takeIf { margin >= if (speed == null && ratios[r] != 1.0) ENOUGH_FOR_SPEED else ENOUGH }
    }

    /** Moves every line in [text] to where [fits] say it belongs. The timing in between two of them is worked out. */
    fun apply(text: String, fits: List<Fit>): String {
        val ratio = fits.first().ratio
        val known = fits.filter { it.ratio == ratio }.sortedBy { it.at }
        return TIMES.replace(text) { m ->
            val (start, arrow, end) = m.destructured
            val a = seconds(start)
            // Both ends move alike, so a line never becomes shorter where the timing jumps.
            val shift = shiftAt(known, a * ratio + known.first().shift)
            // A line that belongs before the video starts keeps its place in the file but is never shown.
            val from = max(0.0, a * ratio + shift)
            format(from, start) + arrow + format(max(from, seconds(end) * ratio + shift), end)
        }
    }

    private fun shiftAt(fits: List<Fit>, time: Double): Double {
        val after = fits.firstOrNull { it.at >= time } ?: return fits.last().shift
        val before = fits.lastOrNull { it.at < time } ?: return after.shift
        val part = (time - before.at) / (after.at - before.at)
        // A small difference builds up slowly. A big one is a cut somewhere in between, so the closer one counts.
        return when {
            abs(after.shift - before.shift) <= DRIFT -> before.shift + part * (after.shift - before.shift)
            part < 0.5 -> before.shift
            else -> after.shift
        }
    }

    /** 0.1% of speed, which [RATIOS] leaves out, is this much over 50 minutes. */
    private const val DRIFT = 3.0

    private fun format(time: Double, like: String): String {
        val ms = (time * 1000).roundToLong()
        val mark = if (',' in like) ',' else '.'
        return "%02d:%02d:%02d%c%03d".format(java.util.Locale.ROOT, ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, mark, ms % 1000)
    }

    private inline fun runningSum(size: Int, value: (Int) -> Double): DoubleArray {
        val sums = DoubleArray(size + 1)
        for (i in 0 until size) sums[i + 1] = sums[i] + value(i)
        return sums
    }
}
// <-- KANSHO
