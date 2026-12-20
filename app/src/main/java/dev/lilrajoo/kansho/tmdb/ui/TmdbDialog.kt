package dev.lilrajoo.kansho.tmdb.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.tmdb.MediaType
import dev.lilrajoo.kansho.tmdb.TmdbDetails
import dev.lilrajoo.kansho.tmdb.TmdbHit
import dev.lilrajoo.kansho.tmdb.TmdbImages
import dev.lilrajoo.kansho.tmdb.TmdbMatcher
import dev.lilrajoo.kansho.tmdb.TmdbRepository
import dev.lilrajoo.kansho.tmdb.TmdbSeason
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.model.Manga
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
private sealed interface Phase {
    data object Loading : Phase
    data class Pick(val hits: List<TmdbHit>, val query: String, val empty: Boolean) : Phase
    data class Show(val details: TmdbDetails, val seasons: List<TmdbSeason>, val auto: Boolean) : Phase
    data class Failed(val message: String) : Phase
}

/** Match a library entry with TMDB, then show what TMDB knows about it. */
@Composable
fun TmdbDialog(manga: Manga, onDismissRequest: () -> Unit, onChanged: () -> Unit = {}) {
    val repo = remember { Injekt.get<TmdbRepository>() }
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf<Phase>(Phase.Loading) }
    var query by remember { mutableStateOf(manga.title) }

    suspend fun load(id: Long, type: MediaType, auto: Boolean) {
        phase = Phase.Loading
        val client = repo.client() ?: return
        phase = try {
            val d = client.details(id, type)
            val seasons = if (type == MediaType.Tv) {
                d.seasons.filter { it.number > 0 }.take(MAX_SEASONS).map { runCatching { client.season(id, it.number) }.getOrNull() ?: it }
            } else {
                emptyList()
            }
            repo.saveMatch(manga, d)
            onChanged()
            Phase.Show(d, seasons, auto)
        } catch (e: Exception) {
            Phase.Failed(e.message ?: e.toString())
        }
    }

    suspend fun search(q: String, allowAuto: Boolean) {
        phase = Phase.Loading
        val client = repo.client() ?: return
        try {
            val (title, year) = TmdbMatcher.splitYear(q)
            val hits = TmdbMatcher.rank(q, client.search(title, year))
            val sure = if (allowAuto) TmdbMatcher.confidentMatch(q, hits) else null
            if (sure != null) {
                repo.setLink(manga.id, sure)
                load(sure.id, sure.type, auto = true)
            } else {
                phase = Phase.Pick(hits.take(MAX_HITS), q, hits.isEmpty())
            }
        } catch (e: Exception) {
            phase = Phase.Failed(e.message ?: e.toString())
        }
    }

    LaunchedEffect(manga.id) {
        if (!repo.enabled) return@LaunchedEffect
        val link = repo.link(manga.id)
        if (link != null) load(link.tmdbId, link.type, auto = false) else search(manga.title, allowAuto = true)
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(KSR.strings.tmdb_match)) },
        confirmButton = {
            val p = phase
            if (p is Phase.Show) {
                TextButton(onClick = { scope.launch { search(manga.title, allowAuto = false) } }) {
                    Text(stringResource(KSR.strings.tmdb_change_match))
                }
            }
        },
        dismissButton = {
            val p = phase
            Row {
                if (p is Phase.Show) {
                    TextButton(onClick = {
                        scope.launch {
                            repo.unlink(manga.id)
                            onChanged()
                            onDismissRequest()
                        }
                    }) {
                        Text(stringResource(KSR.strings.tmdb_unlink))
                    }
                }
                TextButton(onClick = onDismissRequest) { Text(stringResource(tachiyomi.i18n.MR.strings.action_close)) }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!repo.enabled) {
                    Text(stringResource(KSR.strings.tmdb_set_key))
                } else {
                    when (val p = phase) {
                        Phase.Loading -> CircularProgressIndicator()
                        is Phase.Failed -> Text(stringResource(KSR.strings.tmdb_error, p.message))
                        is Phase.Pick -> PickList(p, query, { query = it }, onSearch = { scope.launch { search(query, false) } }) { hit ->
                            scope.launch {
                                repo.setLink(manga.id, hit)
                                load(hit.id, hit.type, auto = false)
                            }
                        }
                        is Phase.Show -> Details(p)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(KSR.strings.tmdb_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        },
    )
}

@Composable
private fun PickList(
    p: Phase.Pick,
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onPick: (TmdbHit) -> Unit,
) {
    OutlinedTextField(value = query, onValueChange = onQuery, modifier = Modifier.fillMaxWidth(), singleLine = true)
    TextButton(onClick = onSearch) { Text(stringResource(KSR.strings.tmdb_search)) }
    if (p.empty) Text(stringResource(KSR.strings.tmdb_no_results))
    p.hits.forEach { hit ->
        Row(Modifier.fillMaxWidth().clickable { onPick(hit) }.padding(vertical = 6.dp)) {
            AsyncImage(
                model = TmdbImages.poster(hit.posterPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 48.dp, height = 72.dp),
            )
            Column(Modifier.padding(start = 10.dp)) {
                Text(
                    "${hit.title}${hit.year?.let { " ($it)" }.orEmpty()} · ${if (hit.type == MediaType.Tv) "TV" else "Movie"}",
                    style = MaterialTheme.typography.titleSmall,
                )
                hit.overview?.let { Text(it, maxLines = 3, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun Details(p: Phase.Show) {
    val d = p.details
    AsyncImage(
        model = TmdbImages.backdrop(d.backdropPath),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().height(110.dp),
    )
    Row(Modifier.padding(top = 8.dp)) {
        AsyncImage(
            model = TmdbImages.poster(d.posterPath),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 80.dp, height = 120.dp),
        )
        Column(Modifier.padding(start = 10.dp)) {
            Text("${d.title}${d.year?.let { " ($it)" }.orEmpty()}", style = MaterialTheme.typography.titleMedium)
            if (d.genres.isNotEmpty()) Text(d.genres.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            d.rating?.let { Text(stringResource(KSR.strings.tmdb_rating, it, d.voteCount), style = MaterialTheme.typography.bodySmall) }
            if (p.auto) Text(stringResource(KSR.strings.tmdb_auto_matched), style = MaterialTheme.typography.labelSmall)
        }
    }
    d.overview?.let { Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium) }
    if (d.cast.isNotEmpty()) {
        Text(stringResource(KSR.strings.tmdb_cast), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
        Text(d.cast.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodySmall)
    }
    if (p.seasons.isNotEmpty()) {
        Text(stringResource(KSR.strings.tmdb_seasons), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
        p.seasons.forEach { s ->
            Text("${s.name ?: "Season ${s.number}"}${s.airDate?.let { " · $it" }.orEmpty()}", style = MaterialTheme.typography.labelLarge)
            s.episodes.forEach { e ->
                Text("${e.number}. ${e.name.orEmpty()}${e.airDate?.let { " · $it" }.orEmpty()}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private const val MAX_SEASONS = 20
private const val MAX_HITS = 15
// <-- KANSHO
