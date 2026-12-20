package eu.kanade.tachiyomi.ui.updates

import android.content.Context
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.core.preference.asState
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.NavigatorAdaptiveSheet
import eu.kanade.presentation.manga.EpisodeOptionsDialogScreen
import eu.kanade.presentation.updates.UpdateScreen
import eu.kanade.presentation.updates.UpdatesDeleteConfirmationDialog
import eu.kanade.presentation.updates.UpdatesFilterDialog
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.updates.UpdatesScreenModel.Event
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import mihon.feature.upcoming.UpcomingScreen
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.updates.model.UpdatesWithRelations
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy

data object UpdatesTab : Tab {
    @Suppress("unused")
    private fun readResolve(): Any = UpdatesTab

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_updates_enter)
            return TabOptions(
                index = 1u,
                title = stringResource(MR.strings.label_recent_updates),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    // KANSHO -->
    private val resumeEvent = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private val sidePref by lazy { Injekt.get<tachiyomi.core.common.preference.PreferenceStore>().getInt("kansho_updates_history_side", 0) }
    const val SIDE_UPDATES = 0
    const val SIDE_HISTORY = 1

    fun setSide(side: Int) = sidePref.set(side)

    override suspend fun onReselect(navigator: Navigator) {
        resumeEvent.send(Unit)
    }
    // <-- KANSHO

    // KANSHO -->
    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val updatesModel = rememberScreenModel { UpdatesScreenModel() }
        val historyModel = rememberScreenModel { eu.kanade.tachiyomi.ui.history.HistoryScreenModel() }
        val updatesState by updatesModel.state.collectAsState()
        val historyState by historyModel.state.collectAsState()

        val side by sidePref.collectAsState()
        // The saved side is the single source of truth: it survives rotation and process death.
        val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = side.coerceIn(0, 1)) { 2 }
        LaunchedEffect(side) {
            if (pager.currentPage != side.coerceIn(0, 1)) pager.animateScrollToPage(side.coerceIn(0, 1))
        }
        LaunchedEffect(pager) {
            androidx.compose.runtime.snapshotFlow { pager.settledPage }.collect { sidePref.set(it) }
        }
        LaunchedEffect(Unit) {
            var last = 0L
            for (event in resumeEvent) {
                // A fast triple tap must not start the player twice.
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - last < 2000) continue
                last = now
                eu.kanade.tachiyomi.ui.history.HistoryTab.resumeLastWatched(context)
            }
        }

        val selecting = updatesState.selectionMode || historyState.selectionMode
        tachiyomi.presentation.core.components.material.Scaffold(
            topBar = { scrollBehavior ->
                if (pager.currentPage == SIDE_HISTORY) {
                    eu.kanade.presentation.history.HistoryTopBar(
                        state = historyState,
                        onSearchQueryChange = historyModel::updateSearchQuery,
                        onDialogChange = historyModel::setDialog,
                        toggleSelectionMode = historyModel::toggleSelectionMode,
                        onSelectAll = historyModel::toggleAllSelection,
                        onInvertSelection = historyModel::invertSelection,
                        onFilterClicked = historyModel::showFilterDialog,
                        hasActiveFilters = historyState.hasActiveFilters,
                        scrollBehavior = scrollBehavior,
                    )
                } else {
                    eu.kanade.presentation.updates.UpdatesAppBar(
                        onCalendarClicked = { navigator.push(UpcomingScreen()) },
                        onUpdateLibrary = { updatesModel.updateLibrary() },
                        onFilterClicked = updatesModel::showFilterDialog,
                        hasFilters = updatesState.hasActiveFilters,
                        actionModeCounter = updatesState.selected.size,
                        onSelectAll = { updatesModel.toggleAllSelection(true) },
                        onInvertSelection = updatesModel::invertSelection,
                        onCancelActionMode = { updatesModel.toggleAllSelection(false) },
                        scrollBehavior = scrollBehavior,
                        searchQuery = updatesState.searchQuery,
                        onSearchQueryChange = updatesModel::updateSearchQuery,
                    )
                }
            },
        ) { contentPadding ->
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.fillMaxSize().padding(contentPadding),
            ) {
                androidx.compose.material3.PrimaryTabRow(selectedTabIndex = pager.currentPage) {
                    listOf(MR.strings.label_recent_updates, MR.strings.label_recent_manga).forEachIndexed { i, title ->
                        androidx.compose.material3.Tab(
                            selected = pager.currentPage == i,
                            onClick = { scope.launch { pager.animateScrollToPage(i) } },
                            text = { androidx.compose.material3.Text(stringResource(title)) },
                            unselectedContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                androidx.compose.foundation.pager.HorizontalPager(
                    state = pager,
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    userScrollEnabled = !selecting,
                    verticalAlignment = androidx.compose.ui.Alignment.Top,
                ) { page ->
                    if (page == SIDE_HISTORY) {
                        eu.kanade.tachiyomi.ui.history.HistoryTab.HistoryContent(embedded = true, screenModel = historyModel)
                    } else {
                        UpdatesContent(embedded = true, screenModel = updatesModel)
                    }
                }
            }
        }
    }

    @Composable
    fun UpdatesContent(
        embedded: Boolean = false,
        screenModel: UpdatesScreenModel = rememberScreenModel { UpdatesScreenModel() },
    ) {
        // <-- KANSHO
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val settingsScreenModel = rememberScreenModel { UpdatesSettingsScreenModel() }
        val state by screenModel.state.collectAsState()
        val scope = rememberCoroutineScope()

        // KMK -->
        val usePanoramaCover by settingsScreenModel.updatesPreferences.usePanoramaCover().collectAsState()
        // KMK <--

        UpdateScreen(
            state = state,
            snackbarHostState = screenModel.snackbarHostState,
            lastUpdated = screenModel.lastUpdated,
            onClickCover = { item -> navigator.push(MangaScreen(item.update.mangaId)) },
            onSelectAll = screenModel::toggleAllSelection,
            onInvertSelection = screenModel::invertSelection,
            onUpdateLibrary = screenModel::updateLibrary,
            onDownloadChapter = screenModel::downloadChapters,
            onMultiBookmarkClicked = screenModel::bookmarkUpdates,
            // AY -->
            onMultiFillermarkClicked = screenModel::fillermarkUpdates,
            // <-- AY
            onMultiMarkAsReadClicked = screenModel::markUpdatesRead,
            onMultiDeleteClicked = screenModel::showConfirmDeleteChapters,
            // KMK -->
            updateSwipeStartAction = screenModel.chapterSwipeStartAction,
            updateSwipeEndAction = screenModel.chapterSwipeEndAction,
            onUpdateSwipe = screenModel::updateSwipe,
            // KMK <--
            onUpdateSelected = screenModel::toggleSelection,
            onOpenChapter = { updateItem: UpdatesItem, altPlayer: Boolean ->
                scope.launchIO {
                    openEpisode(context, updateItem.update, altPlayer)
                }
            },
            onCalendarClicked = { navigator.push(UpcomingScreen()) },
            onFilterClicked = screenModel::showFilterDialog,
            hasActiveFilters = state.hasActiveFilters,
            // KMK -->
            usePanoramaCover = usePanoramaCover,
            collapseToggle = screenModel::toggleExpandedState,
            // KMK <--
            // KANSHO -->
            embedded = embedded,
            // <-- KANSHO
        )

        val onDismissDialog = { screenModel.setDialog(null) }
        when (val dialog = state.dialog) {
            is UpdatesScreenModel.Dialog.DeleteConfirmation -> {
                UpdatesDeleteConfirmationDialog(
                    onDismissRequest = onDismissDialog,
                    onConfirm = { screenModel.deleteChapters(dialog.toDelete) },
                )
            }
            is UpdatesScreenModel.Dialog.FilterSheet -> {
                UpdatesFilterDialog(
                    onDismissRequest = onDismissDialog,
                    screenModel = settingsScreenModel,
                )
            }
            is UpdatesScreenModel.Dialog.ShowQualities -> {
                EpisodeOptionsDialogScreen.onDismissDialog = onDismissDialog
                NavigatorAdaptiveSheet(
                    screen = EpisodeOptionsDialogScreen(
                        useExternalDownloader = screenModel.useExternalDownloader,
                        episodeTitle = dialog.episodeTitle,
                        episodeId = dialog.episodeId,
                        animeId = dialog.animeId,
                        sourceId = dialog.sourceId,
                    ),
                    onDismissRequest = onDismissDialog,
                )
            }

            null -> {}
        }

        LaunchedEffect(Unit) {
            screenModel.events.collectLatest { event ->
                when (event) {
                    Event.InternalError -> screenModel.snackbarHostState.showSnackbar(
                        context.stringResource(MR.strings.internal_error),
                    )
                    is Event.LibraryUpdateTriggered -> {
                        val msg = if (event.started) {
                            MR.strings.updating_library
                        } else {
                            MR.strings.update_already_running
                        }
                        screenModel.snackbarHostState.showSnackbar(context.stringResource(msg))
                    }
                }
            }
        }

        LaunchedEffect(state.selectionMode) {
            HomeScreen.showBottomNav(!state.selectionMode)
        }

        LaunchedEffect(state.isLoading) {
            if (!state.isLoading) {
                (context as? MainActivity)?.ready = true

                // AM (DISCORD) -->
                with(DiscordRPCService) {
                    // ANK -->
                    requestScreen(context, DiscordScreen.UPDATES)
                    // ANK <--
                }
                // <-- AM (DISCORD)
            }
        }
        DisposableEffect(Unit) {
            screenModel.resetNewUpdatesCount()

            onDispose {
                screenModel.resetNewUpdatesCount()
            }
        }
    }

    private suspend fun openEpisode(context: Context, update: UpdatesWithRelations, altPlayer: Boolean = false) {
        val playerPreferences: PlayerPreferences by injectLazy()
        val extPlayer = playerPreferences.alwaysUseExternalPlayer().get() != altPlayer
        MainActivity.startPlayerActivity(
            context,
            update.animeId,
            update.episodeId,
            extPlayer,
        )
    }
}
