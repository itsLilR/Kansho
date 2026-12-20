package dev.lilrajoo.kansho.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.tmdb.TmdbRepository
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
/** "Add to Home" pin plus Netflix-style rating, with the TMDB rating beside it when matched. */
@Composable
fun PinRateRow(animeId: Long, modifier: Modifier = Modifier) {
    val repo = remember { Injekt.get<KanshoEntryRepository>() }
    val tmdb = remember { Injekt.get<TmdbRepository>() }
    val scope = rememberCoroutineScope()
    val entry by remember(animeId) { repo.subscribe(animeId) }.collectAsState(KanshoEntry(animeId, false, false, 0))
    var menu by remember { mutableStateOf(false) }
    var tmdbRating by remember(animeId) { mutableStateOf<Double?>(null) }
    LaunchedEffect(animeId) {
        tmdbRating = runCatching {
            val link = tmdb.link(animeId) ?: return@runCatching null
            tmdb.client()?.details(link.tmdbId, link.type)?.rating
        }.getOrNull()
    }

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AssistChip(
            onClick = { scope.launch { repo.setPinned(animeId, !entry.pinned) } },
            label = { Text(stringResource(if (entry.pinned) KSR.strings.action_on_home else KSR.strings.action_add_to_home)) },
            leadingIcon = { Icon(if (entry.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, null) },
        )
        AssistChip(
            onClick = { menu = true },
            label = {
                val label = when (entry.rating) {
                    -1 -> KSR.strings.rating_not_for_me
                    1 -> KSR.strings.rating_like
                    2 -> KSR.strings.rating_love
                    else -> KSR.strings.action_rate
                }
                Text(stringResource(label) + (tmdbRating?.let { "  ★ %.1f".format(it) } ?: ""))
            },
            leadingIcon = {
                Icon(
                    when (entry.rating) {
                        -1 -> Icons.Outlined.ThumbDown
                        2 -> Icons.Outlined.Favorite
                        else -> Icons.Outlined.ThumbUp
                    },
                    null,
                )
            },
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            listOf(
                -1 to KSR.strings.rating_not_for_me,
                1 to KSR.strings.rating_like,
                2 to KSR.strings.rating_love,
            ).forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        menu = false
                        scope.launch { repo.setRating(animeId, if (entry.rating == value) 0 else value) }
                    },
                )
            }
        }
    }
}
// <-- KANSHO
