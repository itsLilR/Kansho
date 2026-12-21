package dev.lilrajoo.kansho.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.NotificationsNone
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.tmdb.TmdbRepository
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
/** Netflix-style rating with the tracker score (or TMDB rating) beside it. */
@Composable
fun RatingRow(animeId: Long, modifier: Modifier = Modifier) {
    val repo = remember { Injekt.get<KanshoEntryRepository>() }
    val tmdb = remember { Injekt.get<TmdbRepository>() }
    val scope = rememberCoroutineScope()
    val entry by remember(animeId) { repo.subscribe(animeId) }.collectAsState(KanshoEntry(animeId, false, false, 0))
    var menu by remember { mutableStateOf(false) }
    var showCollections by remember { mutableStateOf(false) }
    var tmdbRating by remember(animeId) { mutableStateOf<Double?>(null) }
    // Tracker score (AniList/MAL/...) wins; otherwise the TMDB rating.
    val tracks by remember(animeId) { Injekt.get<tachiyomi.domain.track.interactor.GetTracks>().subscribe(animeId) }
        .collectAsState(emptyList())
    val trackerScore = tracks.map { it.score }.filter { it > 0 }.maxOrNull()
    val shownRating = trackerScore ?: tmdbRating
    LaunchedEffect(animeId) {
        tmdbRating = runCatching {
            val link = tmdb.link(animeId) ?: return@runCatching null
            tmdb.client()?.details(link.tmdbId, link.type)?.rating
        }.getOrNull()
    }

    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AssistChip(
            onClick = { menu = true },
            label = {
                val label = when (entry.rating) {
                    -1 -> KSR.strings.rating_not_for_me
                    1 -> KSR.strings.rating_like
                    2 -> KSR.strings.rating_love
                    else -> KSR.strings.action_rate
                }
                Text(stringResource(label) + (shownRating?.let { "  ★ %.1f".format(it) } ?: ""), maxLines = 1)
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
        // KANSHO -->
        val bell by remember(animeId) { repo.subscribeNotify(animeId) }.collectAsState(false)
        AssistChip(
            onClick = { scope.launch { repo.setNotify(animeId, !bell) } },
            label = { Text(stringResource(if (bell) KSR.strings.alerts_on else KSR.strings.alerts_off), maxLines = 1) },
            leadingIcon = {
                Icon(if (bell) Icons.Filled.Notifications else Icons.Outlined.NotificationsNone, null)
            },
        )
        // <-- KANSHO
        AssistChip(
            onClick = { showCollections = true },
            label = { Text(stringResource(KSR.strings.collection_short), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Outlined.LibraryAdd, null) },
        )
        if (showCollections) {
            CollectionDialog(animeId) { showCollections = false }
        }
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

@Composable
private fun CollectionDialog(animeId: Long, onDismiss: () -> Unit) {
    val repo = remember { Injekt.get<CollectionRepository>() }
    val scope = rememberCoroutineScope()
    val all by remember { repo.subscribeCollections() }.collectAsState(emptyList())
    val mine by remember(animeId) { repo.subscribeFor(animeId) }.collectAsState(emptySet())
    var newName by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KSR.strings.add_to_collection)) },
        text = {
            androidx.compose.foundation.layout.Column {
                all.forEach { c ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(
                            checked = c.id in mine,
                            onCheckedChange = { scope.launch { repo.setMember(c.id, animeId, it) } },
                        )
                        Text(c.name)
                    }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(KSR.strings.new_collection)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = {
                    scope.launch {
                        repo.create(newName)?.let { repo.setMember(it, animeId, true) }
                        onDismiss()
                    }
                },
            ) { Text("OK") }
        },
    )
}
// <-- KANSHO
