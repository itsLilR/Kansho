package dev.lilrajoo.kansho.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.tmdb.TmdbRepository
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate

// KANSHO -->
/**
 * "S2E5 in 3 days" / "New episode today" for a TMDB-linked TV show, or null (no key, offline, movie,
 * nothing upcoming). [short] gives the compact form used on cover badges.
 */
@Composable
fun nextEpisodeLabel(animeId: Long, short: Boolean = false): String? {
    val repo = remember { Injekt.get<TmdbRepository>() }
    val next by produceState<dev.lilrajoo.kansho.tmdb.NextEpisode?>(repo.peekNextEpisode(animeId)?.value, animeId) {
        // Known already (scrolled back into view): nothing to load.
        if (repo.peekNextEpisode(animeId) != null) return@produceState
        value = runCatching { repo.nextEpisode(animeId) }.getOrNull()
    }
    val n = next ?: return null
    val days = n.daysUntil(LocalDate.now()) ?: return null
    return when {
        days == 0 -> stringResource(if (short) KSR.strings.next_ep_short_today else KSR.strings.next_ep_today)
        days == 1 && !short -> stringResource(KSR.strings.next_ep_tomorrow, n.season, n.episode)
        short -> stringResource(KSR.strings.next_ep_short, n.season, n.episode, days)
        else -> stringResource(KSR.strings.next_ep_days, n.season, n.episode, days)
    }
}
// <-- KANSHO

// KANSHO -->
/** One quiet line on the show page. */
@Composable
fun NextEpisodeLine(animeId: Long, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val text = nextEpisodeLabel(animeId) ?: return
    androidx.compose.material3.Text(
        text,
        modifier = modifier,
        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
        color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
    )
}
// <-- KANSHO
