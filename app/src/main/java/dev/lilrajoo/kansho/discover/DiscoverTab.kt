package dev.lilrajoo.kansho.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.tmdb.DiscoverPlans
import dev.lilrajoo.kansho.tmdb.DiscoverRow
import dev.lilrajoo.kansho.tmdb.FilterType
import dev.lilrajoo.kansho.tmdb.PopularWindow
import dev.lilrajoo.kansho.tmdb.TmdbHit
import dev.lilrajoo.kansho.tmdb.TmdbImages
import dev.lilrajoo.kansho.tmdb.TrendingWindow
import eu.kanade.presentation.components.TabContent
import eu.kanade.presentation.more.settings.screen.SettingsBrowseScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import tachiyomi.presentation.core.i18n.stringResource

// KANSHO -->
@Composable
fun Screen.discoverTab(): TabContent {
    val navigator = LocalNavigator.currentOrThrow
    val model = rememberScreenModel { DiscoverModel() }
    val state by model.state.collectAsState()

    return TabContent(
        titleRes = KSR.strings.discover_title,
        content = { contentPadding, _ ->
            LaunchedEffect(Unit) { model.refreshKey() }
            Column(Modifier.padding(contentPadding)) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = model::setQuery,
                    singleLine = true,
                    placeholder = { Text(stringResource(KSR.strings.discover_search_hint)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (state.searching) {
                    SearchResults(state, model) { id -> navigator.push(MangaScreen(id, true)) }
                } else {
                    Rows(state, model) { navigator.push(SettingsBrowseScreen) }
                }
            }
            state.detail?.let { hit ->
                DetailSheet(state, hit, model)
            }
        },
    )
}

@Composable
private fun Rows(state: DiscoverState, model: DiscoverModel, openSettings: () -> Unit) {
    if (!state.hasKey) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(KSR.strings.discover_no_key))
            Button(onClick = openSettings, modifier = Modifier.padding(top = 12.dp)) {
                Text(stringResource(KSR.strings.discover_open_settings))
            }
        }
        return
    }
    FilterRow(state, model)
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        items(DiscoverRow.entries.toList()) { row ->
            val title = when {
                DiscoverPlans.isCinemas(state.filters.type, row) -> KSR.strings.discover_row_cinemas
                row == DiscoverRow.Trending -> KSR.strings.discover_row_trending
                row == DiscoverRow.Popular -> KSR.strings.discover_row_popular
                row == DiscoverRow.TopRated -> KSR.strings.discover_row_top_rated
                row == DiscoverRow.Airing -> KSR.strings.discover_row_airing
                else -> KSR.strings.discover_row_upcoming
            }
            Text(
                stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
            )
            when (val r = state.rows[row]) {
                is RowState.Loaded -> LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(r.hits, key = { "${it.type}${it.id}" }) { hit ->
                        Poster(
                            hit.title,
                            TmdbImages.poster(hit.posterPath),
                            state.library.contains(hit),
                        ) { model.openDetail(hit) }
                    }
                }
                RowState.Failed -> Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(KSR.strings.discover_row_failed))
                    TextButton(onClick = model::retry) { Text(stringResource(KSR.strings.discover_retry)) }
                }
                else -> Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().aspectRatio(5f))
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterRow(state: DiscoverState, model: DiscoverModel) {
    val f = state.filters
    var typeMenu by remember { mutableStateOf(false) }
    var trendMenu by remember { mutableStateOf(false) }
    var popMenu by remember { mutableStateOf(false) }
    var genreDialog by remember { mutableStateOf(false) }

    @Composable
    fun menuChip(
        open: Boolean,
        setOpen: (Boolean) -> Unit,
        label: String,
        selected: Boolean,
        options: List<Pair<String, () -> Unit>>,
    ) {
        Box {
            FilterChip(selected = selected, onClick = { setOpen(true) }, label = { Text(label) })
            DropdownMenu(expanded = open, onDismissRequest = { setOpen(false) }) {
                options.forEach { (text, action) ->
                    DropdownMenuItem(text = { Text(text) }, onClick = {
                        setOpen(false)
                        action()
                    })
                }
            }
        }
    }

    val typeNames = listOf(
        FilterType.All to stringResource(KSR.strings.discover_kind_all),
        FilterType.Tv to stringResource(KSR.strings.discover_kind_tv),
        FilterType.Movies to stringResource(KSR.strings.discover_kind_movies),
        FilterType.Anime to stringResource(KSR.strings.discover_kind_anime),
    )
    val trendNames = listOf(
        TrendingWindow.Day to stringResource(KSR.strings.discover_time_today),
        TrendingWindow.Week to stringResource(KSR.strings.discover_time_week),
        TrendingWindow.Month to stringResource(KSR.strings.discover_time_month),
        TrendingWindow.Year to stringResource(KSR.strings.discover_time_year),
    )
    val popNames = listOf(
        PopularWindow.Week to stringResource(KSR.strings.discover_time_week),
        PopularWindow.Month to stringResource(KSR.strings.discover_time_month),
        PopularWindow.Year to stringResource(KSR.strings.discover_time_year),
        PopularWindow.AllTime to stringResource(KSR.strings.discover_time_all),
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        menuChip(
            typeMenu,
            { typeMenu = it },
            typeNames.first { it.first == f.type }.second,
            f.type != FilterType.All,
            typeNames.map { (t, n) -> n to { model.setKind(t) } },
        )
        FilterChip(
            selected = f.genres.isNotEmpty(),
            onClick = { genreDialog = true },
            label = {
                val base = stringResource(KSR.strings.discover_genre)
                Text(if (f.genres.isEmpty()) base else "$base · ${f.genres.size}")
            },
        )
        menuChip(
            trendMenu,
            { trendMenu = it },
            stringResource(KSR.strings.discover_row_trending) + " · " + trendNames.first { it.first == f.trending }.second,
            f.trending != TrendingWindow.Week,
            trendNames.map { (w, n) -> n to { model.setTrending(w) } },
        )
        menuChip(
            popMenu,
            { popMenu = it },
            stringResource(KSR.strings.discover_row_popular) + " · " + popNames.first { it.first == f.popular }.second,
            f.popular != PopularWindow.AllTime,
            popNames.map { (w, n) -> n to { model.setPopular(w) } },
        )
        if (!f.isDefault) {
            AssistChip(onClick = model::resetFilters, label = { Text(stringResource(KSR.strings.discover_reset)) })
        }
    }
    if (genreDialog) {
        AlertDialog(
            onDismissRequest = { genreDialog = false },
            confirmButton = {
                TextButton(onClick = { genreDialog = false }) { Text(stringResource(KSR.strings.discover_done)) }
            },
            title = { Text(stringResource(KSR.strings.discover_genre)) },
            text = {
                val names = state.genres.names()
                if (names.isEmpty()) {
                    Text(stringResource(KSR.strings.discover_genres_unavailable))
                } else {
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        names.forEach { name ->
                            FilterChip(
                                selected = name in f.genres,
                                onClick = { model.toggleGenre(name) },
                                label = { Text(name) },
                            )
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun Poster(title: String, url: String?, inLibrary: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(110.dp).clickable(onClick = onClick)) {
        AsyncImage(
            model = url,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)),
        )
        Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        if (inLibrary) {
            Text(
                stringResource(KSR.strings.discover_in_library),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SearchResults(state: DiscoverState, model: DiscoverModel, openManga: (Long) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        state.sections.forEach { section ->
            val title = when (section.origin) {
                Origin.Tmdb -> KSR.strings.discover_section_tmdb
                Origin.Sources -> KSR.strings.discover_section_sources
                Origin.Websites -> KSR.strings.discover_section_websites
            }
            item(key = "h${section.origin}") {
                Text(
                    stringResource(title) + if (section.loading) " …" else "",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                )
                if (!section.loading && section.items.isEmpty()) {
                    Text(
                        stringResource(KSR.strings.discover_no_results),
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item(key = "r${section.origin}") {
                if (section.items.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(section.items) { item ->
                            Poster(
                                item.title + (item.year?.let { " ($it)" } ?: ""),
                                item.thumbnail,
                                item.inLibrary,
                            ) {
                                item.hit?.let(model::openDetail) ?: item.mangaId?.let(openManga)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DetailSheet(state: DiscoverState, hit: TmdbHit, model: DiscoverModel) {
    val info = state.detailInfo
    val inLibrary = state.library.contains(hit)
    ModalBottomSheet(onDismissRequest = model::closeDetail) {
        Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(
                    model = TmdbImages.poster(hit.posterPath),
                    contentDescription = hit.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(110.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(hit.title, style = MaterialTheme.typography.titleLarge)
                    val meta = listOfNotNull(
                        hit.year?.toString(),
                        info?.rating?.takeIf { it > 0 }?.let { "★ %.1f".format(it) },
                    ).joinToString("  ·  ")
                    if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodyMedium)
                    info?.genres?.takeIf { it.isNotEmpty() }?.let {
                        Text(it.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                    }
                    if (inLibrary) {
                        Text(
                            stringResource(KSR.strings.discover_in_library),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            (info?.overview ?: hit.overview)?.takeIf { it.isNotBlank() }?.let { Text(it) }
            Button(onClick = { model.findOnMySites(hit.title) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(KSR.strings.discover_find_on_sites))
            }
        }
    }
}
// <-- KANSHO
