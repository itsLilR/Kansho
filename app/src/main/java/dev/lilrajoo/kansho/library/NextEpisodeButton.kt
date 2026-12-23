package dev.lilrajoo.kansho.library

import androidx.compose.runtime.Composable
import dev.lilrajoo.kansho.i18n.KSR
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

// KANSHO -->
/** What the play button of a show says. [number] is null for a movie or an episode without a number. */
data class NextEpisodeButton(val started: Boolean, val season: Int?, val number: String?) {
    @Composable
    fun text(): String = when {
        number == null -> stringResource(if (started) MR.strings.action_resume else MR.strings.action_start)
        season != null -> stringResource(if (started) KSR.strings.episode_continue_season else KSR.strings.episode_start_season, season.toString(), number)
        else -> stringResource(if (started) KSR.strings.episode_continue else KSR.strings.episode_start, number)
    }

    companion object {
        /** Websites you add keep the season in the number: 20003 is season 2, episode 3. */
        private const val SEASON = 10_000

        fun of(episodes: List<Chapter>, next: Chapter?): NextEpisodeButton {
            val started = episodes.any { it.read } || (next?.lastPageRead ?: 0) > 0
            val number = next?.chapterNumber?.takeIf { it >= 0 && episodes.size > 1 }
                ?: return NextEpisodeButton(started, null, null)
            val season = (number / SEASON).toInt().takeIf { it > 0 }
            val inSeason = if (season == null) number else number % SEASON
            return NextEpisodeButton(started, season, if (inSeason % 1.0 == 0.0) inSeason.toLong().toString() else inSeason.toFloat().toString())
        }
    }
}
// <-- KANSHO
