package dev.lilrajoo.kansho.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EpisodeTickGateTest {
    @Test
    fun savesOncePerInterval() {
        val gate = EpisodeTickGate(saveEveryMs = 5_000)
        val saved = (1..20).count { gate.shouldSave(1, it * 1_000L) }
        // ticks at 1s, 6s, 11s, 16s
        assertEquals(4, saved)
    }

    @Test
    fun savesAfterSeekBack() {
        val gate = EpisodeTickGate()
        assertTrue(gate.shouldSave(1, 60_000))
        assertFalse(gate.shouldSave(1, 61_000))
        assertTrue(gate.shouldSave(1, 10_000))
    }

    @Test
    fun forcedSaveCountsAsLatest() {
        val gate = EpisodeTickGate()
        gate.markSaved(1, 30_000)
        assertFalse(gate.shouldSave(1, 31_000))
    }

    @Test
    fun completionAndDownloadAheadRunOncePerEpisode() {
        val gate = EpisodeTickGate()
        assertTrue(gate.takeCompletion(1))
        assertFalse(gate.takeCompletion(1))
        assertTrue(gate.takeDownloadAhead(1))
        assertFalse(gate.takeDownloadAhead(1))
        // Next episode starts fresh.
        assertTrue(gate.takeCompletion(2))
        assertTrue(gate.takeDownloadAhead(2))
        assertTrue(gate.shouldSave(2, 1_000))
    }
}
