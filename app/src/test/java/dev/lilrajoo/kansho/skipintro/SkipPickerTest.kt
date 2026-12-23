package dev.lilrajoo.kansho.skipintro

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class SkipPickerTest {
    private val marked = IntroTimes(introStart = 60, introEnd = 150, outroStart = 1300, outroEnd = 1400)
    private val intro = SkipWindow(SkipKind.Intro, 60, 150)

    @Test
    fun `an intro can be skipped until it ends and is new for eight seconds`() {
        val windows = SkipPicker.windows(marked, emptyList())
        SkipPicker.pick(windows, 59) shouldBe null
        SkipPicker.pick(windows, 60) shouldBe intro
        SkipPicker.pick(windows, 149) shouldBe intro
        SkipPicker.pick(windows, 150) shouldBe null
        intro.isFresh(67) shouldBe true
        intro.isFresh(68) shouldBe false
    }

    @Test
    fun `bad marks are ignored`() {
        SkipPicker.windows(IntroTimes(introStart = 100, introEnd = 90), emptyList()) shouldBe emptyList()
        SkipPicker.windows(IntroTimes(introStart = 100), emptyList()) shouldBe emptyList()
    }

    @Test
    fun `your own marks win over the ones found online`() {
        val credits = SkipWindow(SkipKind.Outro, 1310, 1420)
        SkipPicker.windows(IntroTimes(introStart = 60, introEnd = 150), listOf(SkipWindow(SkipKind.Intro, 10, 90), credits))
            .shouldContainExactly(intro, credits)
    }

    @Test
    fun `reads the times found online`() {
        val body = """{"tmdb_id":1,"type":"tv","intro":[{"start_ms":25067,"end_ms":115111}],"recap":[{"start_ms":0,"end_ms":0}],
            "credits":[{"start_ms":1370087,"end_ms":1460063}],"preview":[{"start_ms":1460346,"end_ms":null}]}"""
        OnlineIntroTimes.parse(body, 1500)
            .shouldContainExactly(SkipWindow(SkipKind.Intro, 25, 115), SkipWindow(SkipKind.Outro, 1370, 1500))
        // A video half as long is another cut.
        OnlineIntroTimes.parse(body, 200) shouldBe emptyList()
        OnlineIntroTimes.parse("""{"intro":[{"start_ms":null,"end_ms":40000}],"credits":[{"start_ms":1400000,"end_ms":null}]}""", 1500)
            .shouldContainExactly(SkipWindow(SkipKind.Intro, 0, 40), SkipWindow(SkipKind.Outro, 1400, 1500))
    }
}
// <-- KANSHO
