package dev.lilrajoo.kansho.tmdb

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NextEpisodeMemoTest {
    private var clock = 0L
    private val memo = NextEpisodeMemo(ttlMs = 1_000, now = { clock })
    private val next = NextEpisode(2, 5, "2030-01-01")

    @Test
    fun unknownIsNotAHit() {
        assertNull(memo.peek(1))
    }

    @Test
    fun remembersValueAndRememberedNothing() {
        memo.put(1, next)
        memo.put(2, null)
        assertEquals(next, memo.peek(1)?.value)
        assertNotNull(memo.peek(2))
        assertNull(memo.peek(2)?.value)
    }

    @Test
    fun expiresAndCanBeRemoved() {
        memo.put(1, next)
        clock = 999
        assertNotNull(memo.peek(1))
        clock = 1_000
        assertNull(memo.peek(1))
        memo.put(3, next)
        memo.remove(3)
        assertNull(memo.peek(3))
    }
}
