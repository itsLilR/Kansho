package dev.lilrajoo.kansho.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.lilrajoo.kansho.i18n.KSR
import kotlinx.coroutines.CancellationException
import tachiyomi.presentation.core.i18n.stringResource
import java.text.Collator

// KANSHO -->
private sealed interface Found {
    data object Searching : Found
    data object Failed : Found
    data object NoTitle : Found
    data class Results(val results: SubtitleResults) : Found
}

/** Searches the free subtitle catalogue for the video being played. The guessed title and episode can be corrected. */
@Composable
fun OnlineSubtitlesDialog(
    guess: SubtitleQuery,
    preferred: List<String>,
    find: suspend (SubtitleQuery) -> SubtitleResults?,
    onPick: (OnlineSubtitle) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var title by remember { mutableStateOf(guess.title) }
    var season by remember { mutableStateOf(guess.season?.toString().orEmpty()) }
    var episode by remember { mutableStateOf(guess.episode?.toString().orEmpty()) }
    var attempt by remember { mutableIntStateOf(0) }
    var found by remember { mutableStateOf<Found>(Found.Searching) }
    var language by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(attempt) {
        if (title.isBlank()) {
            found = Found.NoTitle
            return@LaunchedEffect
        }
        found = Found.Searching
        found = try {
            val year = guess.year.takeIf { title == guess.title }
            find(SubtitleQuery(title.trim(), year, season.toIntOrNull(), episode.toIntOrNull()))?.let { Found.Results(it) } ?: Found.NoTitle
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Found.Failed
        }
    }

    Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier.padding(16.dp).widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(0.95f),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val number = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search)
                val search = KeyboardActions(onSearch = { attempt++ })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        title,
                        { title = it },
                        Modifier.weight(1f),
                        label = { Text(stringResource(KSR.strings.subtitles_online_name)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = search,
                    )
                    OutlinedTextField(
                        season,
                        { season = it.filter(Char::isDigit).take(2) },
                        Modifier.width(96.dp),
                        label = { Text(stringResource(KSR.strings.subtitles_online_season), maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = number,
                        keyboardActions = search,
                    )
                    OutlinedTextField(
                        episode,
                        { episode = it.filter(Char::isDigit).take(4) },
                        Modifier.width(72.dp),
                        label = { Text(stringResource(KSR.strings.subtitles_online_episode), maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = number,
                        keyboardActions = search,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        (found as? Found.Results)?.results?.matched ?: stringResource(KSR.strings.subtitles_online_movie_hint),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = onDismissRequest) { Text(stringResource(tachiyomi.i18n.MR.strings.action_cancel)) }
                    TextButton(onClick = { attempt++ }) { Text(stringResource(tachiyomi.i18n.MR.strings.action_search)) }
                }
                when (val f = found) {
                    Found.Searching -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                    Found.Failed -> Text(stringResource(KSR.strings.subtitles_online_failed), Modifier.padding(vertical = 16.dp))
                    Found.NoTitle -> Text(stringResource(KSR.strings.subtitles_online_no_title), Modifier.padding(vertical = 16.dp))
                    is Found.Results -> {
                        val subtitles = f.results.subtitles
                        if (subtitles.isEmpty()) {
                            Text(stringResource(KSR.strings.subtitles_online_none), Modifier.padding(vertical = 16.dp))
                        } else {
                            val languages = remember(f) { languageOrder(subtitles.map { it.lang }) }
                            val selected = language?.takeIf { it in languages } ?: startLanguage(languages, preferred)
                            val shown = remember(f, selected) {
                                subtitles.filter { it.lang == selected }.sortedWith(compareBy(Collator.getInstance()) { it.name })
                            }
                            // Starts at the chosen language, which can be far down the alphabet.
                            val chips = remember(f) { LazyListState(languages.indexOf(selected)) }
                            LazyRow(state = chips, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(languages) { code ->
                                    FilterChip(code == selected, { language = code }, { Text(OnlineSubtitle.languageName(code)) })
                                }
                            }
                            LazyColumn(Modifier.weight(1f)) {
                                items(shown) { s ->
                                    Text(
                                        s.name.ifBlank { s.language },
                                        Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 12.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A to Z by name. */
internal fun languageOrder(codes: List<String>): List<String> =
    codes.distinct().sortedWith(compareBy(Collator.getInstance()) { OnlineSubtitle.languageName(it) })

/** The first of the [preferred] languages there is, then English, then whatever comes first. */
internal fun startLanguage(codes: List<String>, preferred: List<String>): String =
    (preferred + "eng").firstNotNullOfOrNull { want -> codes.firstOrNull { OnlineSubtitle.isLanguage(it, want) } } ?: codes.first()
// <-- KANSHO
