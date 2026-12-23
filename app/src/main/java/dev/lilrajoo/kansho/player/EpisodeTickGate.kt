package dev.lilrajoo.kansho.player

// KANSHO -->
/**
 * Decides which parts of the once-a-second playback tick really need to run. Saving progress, tracker
 * updates, delete-after-watching, duplicate marking and download-ahead used to run on every tick (the last
 * three on every tick past the "seen" mark), each hitting the database or disk and waking the library
 * flows. State is per episode, so opening another episode starts fresh.
 */
class EpisodeTickGate(private val saveEveryMs: Long = 5_000L) {
    private var episodeId: Long = NONE
    private var lastSavedMs: Long = Long.MIN_VALUE
    private var completionHandled = false
    private var downloadAheadHandled = false

    private fun enter(id: Long) {
        if (id != episodeId) {
            episodeId = id
            lastSavedMs = Long.MIN_VALUE
            completionHandled = false
            downloadAheadHandled = false
        }
    }

    /** True for the first tick of an episode, then once per [saveEveryMs] of playback (or any seek back). */
    fun shouldSave(id: Long, positionMs: Long): Boolean {
        enter(id)
        val last = lastSavedMs
        val due = last == Long.MIN_VALUE || positionMs < last || positionMs - last >= saveEveryMs
        if (due) lastSavedMs = positionMs
        return due
    }

    /** True only the first time the episode passes the "seen" mark. */
    fun takeCompletion(id: Long): Boolean {
        enter(id)
        if (completionHandled) return false
        completionHandled = true
        return true
    }

    /** True only the first time the episode passes the download-ahead mark. */
    fun takeDownloadAhead(id: Long): Boolean {
        enter(id)
        if (downloadAheadHandled) return false
        downloadAheadHandled = true
        return true
    }

    /** Lets a forced save (pause, exit) count as the latest one. */
    fun markSaved(id: Long, positionMs: Long) {
        enter(id)
        lastSavedMs = positionMs
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
    }
}
// <-- KANSHO
