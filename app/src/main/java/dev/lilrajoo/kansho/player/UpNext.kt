package dev.lilrajoo.kansho.player

import dev.lilrajoo.kansho.skipintro.SkipWindow

// KANSHO -->
/** The "Up next" card: [seconds] until the next episode starts by itself, null when it only starts on a tap. */
data class UpNextCard(val title: String, val seconds: Int?)

/** Decides when the "Up next" card shows and when the next episode starts. One episode at a time. */
class UpNext {
    private var episode: Long? = null
    private var shownAt: Int? = null
    private var done = false

    /** The user closed the card: this episode plays to its end and stops there. */
    var cancelled = false
        private set

    /** Another server or quality of the same episode keeps what was decided. */
    fun begin(episodeId: Long?) {
        if (episodeId == episode) return
        episode = episodeId
        shownAt = null
        done = false
        cancelled = false
    }

    fun cancel() {
        cancelled = true
    }

    sealed interface Step {
        data object Hidden : Step
        data class Show(val seconds: Int?) : Step

        /** Returned once per episode. */
        data object Play : Step
    }

    fun tick(position: Int, duration: Int, credits: SkipWindow?, autoplay: Boolean): Step {
        if (cancelled || done || duration < MIN_DURATION) return Step.Hidden
        val skipsCredits = endsWithCredits(credits, duration)
        val start = if (skipsCredits) credits!!.start else duration - LAST_SECONDS
        if (position < start || position > duration) {
            shownAt = null
            return Step.Hidden
        }
        if (!autoplay) return Step.Show(null)
        // Without credits to skip, the end of the video starts the next episode, so nothing is cut off.
        if (!skipsCredits) return Step.Show((duration - position).coerceAtLeast(0))
        val from = shownAt?.takeIf { it <= position } ?: position.also { shownAt = it }
        val left = minOf(from + COUNTDOWN, duration) - position
        if (left > 0) return Step.Show(left)
        done = true
        return Step.Play
    }

    /** The user asked for the next episode now. */
    fun play() {
        done = true
    }

    companion object {
        const val COUNTDOWN = 10
        const val LAST_SECONDS = 20
        private const val MIN_DURATION = 180
        private const val TAIL = 10

        /** False when the story goes on after the credits. */
        fun endsWithCredits(credits: SkipWindow?, duration: Int): Boolean =
            credits != null && credits.start >= duration / 2 && credits.start < duration && duration - credits.end <= TAIL
    }
}
// <-- KANSHO
