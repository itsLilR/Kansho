package dev.lilrajoo.kansho.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import dev.lilrajoo.kansho.i18n.KSR
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import exh.recs.RecommendsScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.domain.manga.model.MangaCover as DomainCover

/** Kanshō's start tab: Continue Watching, Recently Added, Favourites, Recommendations. */
data object HomeTab : Tab {
    @Suppress("unused")
    private fun readResolve(): Any = HomeTab

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            return TabOptions(
                index = 5u,
                title = stringResource(KSR.strings.label_home),
                icon = rememberVectorPainter(if (isSelected) Icons.Filled.Home else Icons.Outlined.Home),
            )
        }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = rememberScreenModel { HomeScreenModel() }
        val state by model.state.collectAsState()

        if (state.isEmpty) {
            EmptyScreen(stringRes = KSR.strings.home_empty)
            return
        }
        // KANSHO -->
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            // <-- KANSHO
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            row(KSR.strings.home_continue_watching, state.continueWatching) { navigator.push(MangaScreen(it)) }
            row(KSR.strings.home_recently_added, state.recentlyAdded) { navigator.push(MangaScreen(it)) }
            // KANSHO -->
            row(KSR.strings.home_pinned, state.pinned) { navigator.push(MangaScreen(it)) }
            row(KSR.strings.home_cat_anime, state.anime) { navigator.push(MangaScreen(it)) }
            row(KSR.strings.home_cat_tv, state.tv) { navigator.push(MangaScreen(it)) }
            row(KSR.strings.home_cat_movies, state.movies) { navigator.push(MangaScreen(it)) }
            row(KSR.strings.home_loved, state.loved) { navigator.push(MangaScreen(it)) }
            // <-- KANSHO
            state.recommendationSeed?.let { seed ->
                item {
                    Section(KSR.strings.home_recommendations) {
                        Card(
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .fillMaxWidth()
                                .clickable { navigator.push(RecommendsScreen(RecommendsScreen.Args.SingleSourceManga(seed.id, seed.sourceId))) },
                        ) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                MangaCover.Book(data = seed.cover, modifier = Modifier.width(56.dp))
                                Text(
                                    text = seed.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 3,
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

private fun androidx.compose.foundation.lazy.LazyListScope.row(
    title: dev.icerock.moko.resources.StringResource,
    items: List<HomeItem>,
    onClick: (Long) -> Unit,
) {
    if (items.isEmpty()) return
    item {
        Section(title) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items, key = { it.id }) {
                    Column(Modifier.width(110.dp).clickable { onClick(it.id) }) {
                        MangaCover.Book(data = it.cover, modifier = Modifier.fillMaxWidth())
                        Text(
                            text = it.title,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: dev.icerock.moko.resources.StringResource, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        content()
    }
}

internal data class HomeItem(val id: Long, val sourceId: Long, val title: String, val cover: DomainCover)

internal data class HomeState(
    val loaded: Boolean = false,
    val continueWatching: List<HomeItem> = emptyList(),
    val recentlyAdded: List<HomeItem> = emptyList(),
    val pinned: List<HomeItem> = emptyList(),
    val anime: List<HomeItem> = emptyList(),
    val tv: List<HomeItem> = emptyList(),
    val movies: List<HomeItem> = emptyList(),
    val loved: List<HomeItem> = emptyList(),
    val recommendationSeed: HomeItem? = null,
) {
    val isEmpty get() = loaded && continueWatching.isEmpty() && recentlyAdded.isEmpty()
}

internal class HomeScreenModel(
    getHistory: GetHistory = Injekt.get(),
    getLibraryManga: GetLibraryManga = Injekt.get(),
    getCategories: tachiyomi.domain.category.interactor.GetCategories = Injekt.get(),
    entries: dev.lilrajoo.kansho.library.KanshoEntryRepository = Injekt.get(),
) : StateScreenModel<HomeState>(HomeState()) {

    init {
        screenModelScope.launch {
            combine(
                getHistory.subscribe("", null, null, null),
                getLibraryManga.subscribe(),
                getCategories.subscribe(),
                entries.subscribeAll(),
            ) { history, library, categories, entryMap ->
                val continueWatching = history
                    .distinctBy { it.mangaId }
                    .take(ROW_SIZE)
                    .map { HomeItem(it.mangaId, it.coverData.sourceId, it.title, it.coverData) }
                val items = library.map { it.manga }
                HomeState(
                    loaded = true,
                    continueWatching = continueWatching,
                    recentlyAdded = items.sortedByDescending { it.dateAdded }.take(ROW_SIZE)
                        .map { HomeItem(it.id, it.source, it.title, it.asMangaCover()) },
                    // KANSHO -->
                    pinned = library.filter { entryMap[it.manga.id]?.pinned == true }.map { it.manga }
                        .sortedBy { it.title.lowercase() }.map { it.toHome() },
                    anime = byCategory(library, categories, "Anime"),
                    tv = byCategory(library, categories, "TV shows"),
                    movies = byCategory(library, categories, "Movies"),
                    loved = library.filter { (entryMap[it.manga.id]?.rating ?: 0) >= 2 }.map { it.manga.toHome() }
                        .take(ROW_SIZE),
                    // <-- KANSHO
                    recommendationSeed = continueWatching.firstOrNull(),
                )
            }.collect { s -> mutableState.update { s } }
        }
    }

    // KANSHO -->
    private fun tachiyomi.domain.manga.model.Manga.toHome() = HomeItem(id, source, title, asMangaCover())

    private fun byCategory(
        library: List<tachiyomi.domain.library.model.LibraryManga>,
        categories: List<tachiyomi.domain.category.model.Category>,
        name: String,
    ): List<HomeItem> {
        val id = categories.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id ?: return emptyList()
        return library.filter { id in it.categories }.map { it.manga }
            .sortedByDescending { it.dateAdded }.take(ROW_SIZE).map { it.toHome() }
    }
    // <-- KANSHO

    private companion object {
        const val ROW_SIZE = 20
    }
}
