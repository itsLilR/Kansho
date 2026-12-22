package dev.lilrajoo.kansho.player

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.random.Random

class SubtitleSyncTest {
    @TempDir
    lateinit var dir: File

    private fun talk(seed: Int, length: Double): List<SubtitleSync.Cue> {
        val random = Random(seed)
        var t = 3.0
        return buildList {
            while (t < length - 6) {
                val end = t + 1 + random.nextDouble() * 3
                add(SubtitleSync.Cue(t, end))
                t = end + 0.3 + random.nextDouble() * random.nextDouble() * 12
            }
        }
    }

    /** Noise that is louder while someone talks. */
    private fun sound(talk: List<SubtitleSync.Cue>, from: Double, seconds: Int = SubtitleSync.WINDOW_SECONDS): FloatArray {
        val random = Random(5)
        val bytes = ByteBuffer.allocate(seconds * SubtitleSync.SAMPLE_RATE * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until seconds * SubtitleSync.SAMPLE_RATE) {
            val t = from + i.toDouble() / SubtitleSync.SAMPLE_RATE
            val loud = talk.any { t in it.start..it.end }
            bytes.putShort((random.nextInt(-1000, 1000) * (if (loud) 3 else 1)).toShort())
        }
        return SubtitleSync.loudness(bytes.array())
    }

    private fun time(t: Double) = (t * 1000).toLong().let { "%02d:%02d:%02d,%03d".format(Locale.ROOT, it / 3_600_000, it / 60_000 % 60, it / 1000 % 60, it % 1000) }

    private fun srt(cues: List<SubtitleSync.Cue>, move: (Double) -> Double) =
        cues.mapIndexed { i, c -> "${i + 1}\n${time(move(c.start))} --> ${time(move(c.end))}\nLine $i\n" }.joinToString("\n")

    @Test
    fun `finds a file that is late, or timed for another frame rate`() {
        val talk = talk(1, 1500.0)
        val sound = sound(talk, 600.0)
        listOf<(Double) -> Double>({ it + 7.3 }, { (it + 12) * 23.976 / 25 }, { it }).forEach { move ->
            val text = srt(talk, move)
            val fit = SubtitleSync.fit(sound, 600.0, SubtitleSync.cues(text))
            assertNotNull(fit)
            val fixed = SubtitleSync.cues(SubtitleSync.apply(text, listOf(fit!!)))
            talk.zip(fixed).filter { it.first.start in 600.0..900.0 }.forEach { (real, now) -> assertEquals(real.start, now.start, 0.3) }
        }
    }

    @Test
    fun `leaves another film's subtitles alone`() {
        val sound = sound(talk(1, 1500.0), 600.0)
        for (other in 2..6) assertNull(SubtitleSync.fit(sound, 600.0, SubtitleSync.cues(srt(talk(other, 1500.0)) { it })))
        assertNull(SubtitleSync.fit(sound, 600.0, emptyList()))
        assertNull(SubtitleSync.fit(FloatArray(6000), 600.0, talk(1, 1500.0)))
    }

    @Test
    fun `picks the fitting file and follows a cut in the video`(): Unit = runBlocking {
        val talk = talk(1, 2400.0)
        val good = File(dir, "good.srt").apply { writeText(srt(talk) { if (it < 1000) it + 2 else it - 6 }) }
        val wrong = File(dir, "wrong.srt").apply { writeText(srt(talk(9, 2400.0)) { it }) }
        val matcher = SubtitleMatcher(2400.0) { sound(talk, it) }
        val (file, first) = matcher.best(listOf(wrong, good), 100.0)!!
        assertEquals(good, file)
        assertEquals(-2.0, first.shift, 0.3)
        val fits = matcher.rest(file, first)
        assertEquals(6.0, fits.last().shift, 0.3)
        val fixed = SubtitleSync.cues(SubtitleMatcher.corrected(file, fits).readText())
        listOf(200.0..300.0, 1500.0..2300.0).forEach { part ->
            talk.zip(fixed).filter { it.first.start in part }.forEach { (real, now) -> assertEquals(real.start, now.start, 0.4) }
        }
    }

    @Test
    fun `keeps the way times are written`() {
        val fit = SubtitleSync.Fit(1.0, 1.5, 0.0, 1.0)
        assertEquals("1\n00:00:02,500 --> 00:00:04,000\nHi", SubtitleSync.apply("1\n00:00:01,000 --> 00:00:02,500\nHi", listOf(fit)))
        assertEquals("WEBVTT\n\n00:00:02.500 --> 00:00:04.000 line:0\nHi", SubtitleSync.apply("WEBVTT\n\n00:01.000 --> 00:02.500 line:0\nHi", listOf(fit)))
    }
}
