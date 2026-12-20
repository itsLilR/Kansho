package dev.lilrajoo.kansho.skipintro

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class SkipPickerTest {
    private val times = IntroTimes(introStart = 60, introEnd = 150, outroStart = 1300, outroEnd = 1400)

    @Test
    fun `button shows for eight seconds from the start`() {
        SkipPicker.pick(times, 59) shouldBe null
        SkipPicker.pick(times, 60) shouldBe SkipWindow(SkipKind.Intro, 60, 150)
        SkipPicker.pick(times, 67) shouldBe SkipWindow(SkipKind.Intro, 60, 150)
        SkipPicker.pick(times, 68) shouldBe null
    }

    @Test
    fun `outro works and bad windows are ignored`() {
        SkipPicker.pick(times, 1301) shouldBe SkipWindow(SkipKind.Outro, 1300, 1400)
        SkipPicker.pick(IntroTimes(introStart = 100, introEnd = 90), 100) shouldBe null
        SkipPicker.pick(IntroTimes(introStart = 100), 100) shouldBe null
    }
}
// <-- KANSHO
