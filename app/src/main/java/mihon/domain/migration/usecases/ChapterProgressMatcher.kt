package mihon.domain.migration.usecases

import tachiyomi.domain.chapter.model.Chapter

// KANSHO -->
/**
 * Confident-only progress transfer for migration. A target episode receives watched state only when a
 * source episode has the same recognized episode number and that number is unambiguous on both sides.
 * Unmatched episodes are left untouched (never "marked watched up to the last-read number").
 */
object ChapterProgressMatcher {

    /** Returns the source episode confidently matching [target], or null when uncertain. */
    fun match(target: Chapter, previous: List<Chapter>): Chapter? {
        if (!target.isRecognizedNumber) return null
        val candidates = previous.filter { it.isRecognizedNumber && it.chapterNumber == target.chapterNumber }
        // Ambiguous (duplicate numbers on the old side) -> don't guess.
        return candidates.singleOrNull()
    }

    /** Applies progress from matching previous episodes; returns pairs of (updated target, matched previous). */
    fun apply(targets: List<Chapter>, previous: List<Chapter>): List<Pair<Chapter, Chapter?>> {
        val duplicateTargets = targets
            .filter { it.isRecognizedNumber }
            .groupingBy { it.chapterNumber }
            .eachCount()
            .filterValues { it > 1 }
            .keys
        return targets.map { target ->
            val prev = if (target.chapterNumber in duplicateTargets) null else match(target, previous)
            if (prev == null) {
                target to null
            } else {
                target.copy(read = prev.read, dateFetch = prev.dateFetch, bookmark = prev.bookmark) to prev
            }
        }
    }
}
// <-- KANSHO
