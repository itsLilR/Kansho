package dev.lilrajoo.kansho.player

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// KANSHO -->
class PlayerMemoryTest {
    @Test
    fun `empty memory is detected`() {
        assertTrue(PlayerMemory().isEmpty)
        assertTrue(!PlayerMemory(subOff = true).isEmpty)
    }

    @Test
    fun `round trips through json`() {
        val map = mapOf(7L to PlayerMemory(audio = "ja", sub = "en", subOff = false, speed = 1.25f))
        val back = Json.decodeFromString<Map<Long, PlayerMemory>>(Json.encodeToString(map))
        assertEquals(map, back)
    }
}
// <-- KANSHO
