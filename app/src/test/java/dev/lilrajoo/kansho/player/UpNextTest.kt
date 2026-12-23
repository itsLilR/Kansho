package dev.lilrajoo.kansho.player

import dev.lilrajoo.kansho.player.UpNext.Step
import dev.lilrajoo.kansho.skipintro.SkipKind
import dev.lilrajoo.kansho.skipintro.SkipWindow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class UpNextTest {
    private val credits = SkipWindow(SkipKind.Outro, 1400, 1500)
    private fun UpNext.at(position: Int, credits: SkipWindow? = this@UpNextTest.credits, autoplay: Boolean = true) =
        tick(position, 1500, credits, autoplay)

    @Test
    fun `counts down from the start of the credits and plays once`() {
        val next = UpNext().apply { begin(1) }
        next.at(1399) shouldBe Step.Hidden
        next.at(1400) shouldBe Step.Show(10)
        next.at(1409) shouldBe Step.Show(1)
        next.at(1410) shouldBe Step.Play
        next.at(1411) shouldBe Step.Hidden
    }

    @Test
    fun `going back starts the countdown again`() {
        val next = UpNext().apply { begin(1) }
        next.at(1405) shouldBe Step.Show(10)
        next.at(1300) shouldBe Step.Hidden
        next.at(1420) shouldBe Step.Show(10)
    }

    @Test
    fun `without credits, or with more after them, the episode plays to its end`() {
        val next = UpNext().apply { begin(1) }
        next.at(1479, null) shouldBe Step.Hidden
        next.at(1480, null) shouldBe Step.Show(20)
        next.at(1500, null) shouldBe Step.Show(0)
        val scene = SkipWindow(SkipKind.Outro, 1300, 1400)
        next.at(1350, scene) shouldBe Step.Hidden
        next.at(1490, scene) shouldBe Step.Show(10)
    }

    @Test
    fun `without automatic play it only offers`() {
        val next = UpNext().apply { begin(1) }
        next.at(1400, autoplay = false) shouldBe Step.Show(null)
        next.at(1450, autoplay = false) shouldBe Step.Show(null)
    }

    @Test
    fun `cancelling lasts for the episode, also on another server`() {
        val next = UpNext().apply { begin(1) }
        next.cancel()
        next.begin(1)
        next.at(1400) shouldBe Step.Hidden
        next.cancelled shouldBe true
        next.begin(2)
        next.cancelled shouldBe false
        next.at(1400) shouldBe Step.Show(10)
    }
}
// <-- KANSHO
