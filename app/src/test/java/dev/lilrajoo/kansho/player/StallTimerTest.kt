package dev.lilrajoo.kansho.player

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class StallTimerTest {
    @Test
    fun `fires once after waiting at one place`() {
        val timer = StallTimer(3)
        List(5) { timer.tick(waiting = true, position = 40) } shouldBe listOf(false, false, true, false, false)
    }

    @Test
    fun `playing or moving on starts over`() {
        val timer = StallTimer(3)
        timer.tick(true, 40)
        timer.tick(true, 40)
        timer.tick(false, 41) shouldBe false
        timer.tick(true, 90) shouldBe false
        timer.tick(true, 90) shouldBe false
        timer.tick(true, 120) shouldBe false
        timer.tick(true, 120) shouldBe false
        timer.tick(true, 120) shouldBe true
    }
}
