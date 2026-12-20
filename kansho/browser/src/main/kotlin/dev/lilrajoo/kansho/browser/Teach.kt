package dev.lilrajoo.kansho.browser

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// KANSHO -->
enum class TeachStep { SHOW, EPISODE, VIDEO }

/** One tapped selector and how many elements it matched on the page. */
data class TeachPick(val selector: String, val count: Int, val sample: String)

data class TeachPicks(val show: String? = null, val episode: String? = null, val video: String? = null)

/**
 * Teach mode: the user taps a show, an episode and the video once; the page script reports CSS selectors.
 * [paused] lets the user navigate between steps (taps are not captured while paused).
 */
data class TeachState(
    val startUrl: String,
    val step: TeachStep = TeachStep.SHOW,
    val paused: Boolean = false,
    val picks: Map<TeachStep, TeachPick> = emptyMap(),
) {
    val currentPick: TeachPick? get() = picks[step]
    fun result() = TeachPicks(
        show = picks[TeachStep.SHOW]?.selector,
        episode = picks[TeachStep.EPISODE]?.selector,
        video = picks[TeachStep.VIDEO]?.selector,
    )
}

object Teach {
    private val _state = MutableStateFlow<TeachState?>(null)
    val state: StateFlow<TeachState?> = _state.asStateFlow()

    fun begin(startUrl: String) {
        _state.value = TeachState(startUrl)
    }

    fun cancel() {
        _state.value = null
    }

    fun setPaused(paused: Boolean) = _state.update { it.copy(paused = paused) }

    fun pick(step: TeachStep, pick: TeachPick) = _state.update { it.copy(picks = it.picks + (step to pick)) }

    /**
     * A tap in the page picked [pick] for [step]. Show and episode picks move on to the next step at once, paused, so
     * the user can open a show / an episode (taps pass through) before picking again. Stale picks are ignored.
     */
    @Synchronized
    fun pickAndAdvance(step: TeachStep, pick: TeachPick) {
        val s = _state.value ?: return
        if (s.step != step || s.paused) return
        val picks = s.picks + (step to pick)
        val following = TeachStep.entries.getOrNull(step.ordinal + 1)
        _state.value = if (following == null) s.copy(picks = picks) else s.copy(picks = picks, step = following, paused = true)
    }

    /** Moves to the next step; returns the result once the last one is done. */
    fun next(): TeachPicks? {
        val s = _state.value ?: return null
        val following = TeachStep.entries.getOrNull(s.step.ordinal + 1)
        return if (following == null) {
            _state.value = null
            s.result()
        } else {
            _state.value = s.copy(step = following)
            null
        }
    }

    fun finishNow(): TeachPicks? {
        val s = _state.value ?: return null
        _state.value = null
        return s.result()
    }

    /** What the page script is told: which step is active, or none while paused. */
    fun activeStepName(): String = _state.value?.takeIf { !it.paused }?.step?.name?.lowercase().orEmpty()

    @Synchronized
    private fun MutableStateFlow<TeachState?>.update(f: (TeachState) -> TeachState) {
        value = value?.let(f)
    }
}
// <-- KANSHO
