package dev.lilrajoo.kansho.browser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// KANSHO -->
class TeachTest {
    @Test
    fun `picking a show moves to episodes, paused so the user can open a show`() {
        Teach.begin("https://site.example/")
        Teach.pickAndAdvance(TeachStep.SHOW, TeachPick("div.card", 12, "Show"))
        val s = Teach.state.value!!
        assertEquals(TeachStep.EPISODE, s.step)
        assertTrue(s.paused)
        assertEquals("div.card", s.picks[TeachStep.SHOW]?.selector)
        assertEquals("", Teach.activeStepName())
        // A late duplicate for the old step is ignored.
        Teach.pickAndAdvance(TeachStep.SHOW, TeachPick("x", 1, ""))
        assertEquals("div.card", Teach.state.value!!.picks[TeachStep.SHOW]?.selector)
        Teach.setPaused(false)
        assertEquals("episode", Teach.activeStepName())
        Teach.cancel()
    }

    @Test
    fun `the video pick stays on the last step`() {
        Teach.begin("https://site.example/")
        Teach.pickAndAdvance(TeachStep.SHOW, TeachPick("a", 3, ""))
        Teach.setPaused(false)
        Teach.pickAndAdvance(TeachStep.EPISODE, TeachPick("b", 3, ""))
        Teach.setPaused(false)
        Teach.pickAndAdvance(TeachStep.VIDEO, TeachPick("video", 1, ""))
        val s = Teach.state.value!!
        assertEquals(TeachStep.VIDEO, s.step)
        assertEquals("video", s.currentPick?.selector)
        Teach.cancel()
    }
}
// <-- KANSHO
