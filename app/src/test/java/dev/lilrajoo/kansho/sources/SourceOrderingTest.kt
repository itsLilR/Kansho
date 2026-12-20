package dev.lilrajoo.kansho.sources

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class SourceOrderingTest {
    private data class S(val id: Long, val name: String, val pin: Boolean = false)

    @Test
    fun `pinned first by name then the rest by last used`() {
        val items = listOf(S(1, "Zeta"), S(2, "Alpha", pin = true), S(3, "Beta"), S(4, "Gamma"), S(5, "Able", pin = true))
        val (pinned, rest) = SourceOrdering.split(items, { it.id }, { it.name }, { it.pin }, mapOf(4L to 500L, 1L to 900L))
        pinned.map { it.name } shouldBe listOf("Able", "Alpha")
        rest.map { it.name } shouldBe listOf("Zeta", "Gamma", "Beta")
    }

    @Test
    fun `never used sources fall back to name order`() {
        val (_, rest) = SourceOrdering.split(listOf(S(1, "b"), S(2, "A")), { it.id }, { it.name }, { false }, emptyMap())
        rest.map { it.name } shouldBe listOf("A", "b")
    }
}
// <-- KANSHO
