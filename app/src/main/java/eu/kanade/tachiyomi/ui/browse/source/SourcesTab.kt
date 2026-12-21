package eu.kanade.tachiyomi.ui.browse.source

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined._18UpRating
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.source.model.installedExtension
import eu.kanade.presentation.browse.SourceCategoriesDialog
import eu.kanade.presentation.browse.SourceOptionsDialog
import eu.kanade.presentation.browse.SourcesScreen
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.TabContent
import eu.kanade.tachiyomi.ui.browse.extension.details.ExtensionDetailsScreen
import eu.kanade.tachiyomi.ui.browse.source.SourcesScreen.SmartSearchConfig
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreenModel.Listing
import eu.kanade.tachiyomi.ui.browse.source.feed.SourceFeedScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import exh.ui.smartsearch.SmartSearchScreen
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun Screen.sourcesTab(
    smartSearchConfig: SmartSearchConfig? = null,
): TabContent {
    val navigator = LocalNavigator.currentOrThrow
    val screenModel = rememberScreenModel { SourcesScreenModel(smartSearchConfig = smartSearchConfig) }
    val state by screenModel.state.collectAsState()
    // KANSHO -->
    val liveScope = androidx.compose.runtime.rememberCoroutineScope()
    var showAddWebsite by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var orderFor by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<dev.lilrajoo.kansho.websource.SiteConfig?>(null) }
    var reportFor by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<dev.lilrajoo.kansho.websource.SiteConfig?>(null)
    }
    // <-- KANSHO

    return TabContent(
        // SY -->
        titleRes = when (smartSearchConfig == null) {
            // KANSHO -->
            true -> dev.lilrajoo.kansho.i18n.KSR.strings.my_sources
            // <-- KANSHO
            false -> SYMR.strings.find_in_another_source
        },
        actions = persistentListOf<AppBar.AppBarAction>(
            AppBar.Action(
                title = stringResource(MR.strings.action_global_search),
                icon = Icons.Outlined.TravelExplore,
                onClick = { navigator.push(GlobalSearchScreen(smartSearchConfig?.origTitle ?: "")) },
            ),
            // KMK -->
            AppBar.Action(
                title = stringResource(KMR.strings.action_toggle_nsfw_only),
                icon = Icons.Outlined._18UpRating,
                iconTint = if (state.nsfwOnly) MaterialTheme.colorScheme.error else LocalContentColor.current,
                onClick = { screenModel.toggleNsfwOnly() },
            ),
            // KMK <--
        ).let {
            when (smartSearchConfig) {
                null -> {
                    it.add(
                        AppBar.Action(
                            title = stringResource(MR.strings.action_filter),
                            icon = Icons.Outlined.FilterList,
                            onClick = { navigator.push(SourcesFilterScreen()) },
                        ),
                    )
                }
                // Merge: find in another source
                else -> it
            }
        }.let {
            // KANSHO -->
            // Extensions and Migrate are rarely used, so they live in the overflow menu.
            if (smartSearchConfig == null) {
                val updates by remember {
                    Injekt.get<eu.kanade.domain.source.service.SourcePreferences>().extensionUpdatesCount().changes()
                }.collectAsState(0)
                val extLabel = stringResource(MR.strings.label_extensions)
                it.add(
                    AppBar.OverflowAction(
                        title = if (updates > 0) "$extLabel ($updates)" else extLabel,
                        onClick = { navigator.push(eu.kanade.tachiyomi.ui.browse.extension.ExtensionsScreen()) },
                    ),
                ).add(
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.label_migration),
                        onClick = { navigator.push(eu.kanade.tachiyomi.ui.browse.migration.sources.MigrateSourcesScreen()) },
                    ),
                )
            } else {
                it
            }
            // <-- KANSHO
        },
        // SY <--
        content = { contentPadding, snackbarHostState ->
            SourcesScreen(
                state = state,
                contentPadding = contentPadding,
                onClickItem = { source, listing ->
                    // KANSHO -->
                    uy.kohesive.injekt.Injekt.get<dev.lilrajoo.kansho.sources.SourceUsage>().touch(source.id)
                    val site = if (source.lang == dev.lilrajoo.kansho.websource.WebSource.WEBSITE_LANG) {
                        uy.kohesive.injekt.Injekt.get<dev.lilrajoo.kansho.websource.WebsiteStore>().sites.value.firstOrNull { it.id == source.id }
                    } else {
                        null
                    }
                    if (site != null && site.useLive()) {
                        dev.lilrajoo.kansho.browser.BrowserHolder.open(site.listingUrl)
                        liveScope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browser) }
                        return@SourcesScreen
                    }
                    // <-- KANSHO
                    // SY -->
                    val screen = when {
                        // Search selected source for entries to merge or for the recommending entry
                        smartSearchConfig != null -> SmartSearchScreen(source.id, smartSearchConfig)
                        listing == Listing.Popular && screenModel.useNewSourceNavigation -> SourceFeedScreen(source.id)
                        else -> BrowseSourceScreen(source.id, listing.query)
                    }
                    navigator.push(screen)
                    // SY <--
                },
                onClickPin = screenModel::togglePin,
                onLongClickItem = screenModel::showSourceDialog,
                // KANSHO -->
                onAddSite = { showAddWebsite = true }.takeIf { smartSearchConfig == null },
                // <-- KANSHO
                // KMK -->
                onChangeSearchQuery = screenModel::search,
                // KMK <--
            )

            // KANSHO -->
            if (showAddWebsite) {
                AddWebsiteDialog(
                    onDismiss = { showAddWebsite = false },
                    onOpenInBrowser = { navigator.push(eu.kanade.tachiyomi.ui.browser.KanshoBrowserPageScreen(it)) },
                    onTeach = { navigator.push(eu.kanade.tachiyomi.ui.browser.KanshoBrowserPageScreen(it, teach = true)) },
                )
            }
            orderFor?.let { site ->
                dev.lilrajoo.kansho.servers.ServerOrderDialog(site.id, site.name) { orderFor = null }
            }
            reportFor?.let { site ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { reportFor = null },
                    title = { androidx.compose.material3.Text(site.name) },
                    text = {
                        androidx.compose.foundation.layout.Column {
                            androidx.compose.material3.Text(site.report.render(), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                            androidx.compose.material3.TextButton(onClick = {
                                orderFor = site
                                reportFor = null
                            }) {
                                androidx.compose.material3.Text(stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.server_order))
                            }
                            androidx.compose.material3.TextButton(onClick = {
                                uy.kohesive.injekt.Injekt.get<dev.lilrajoo.kansho.websource.WebsiteStore>().save(site.copy(live = !site.useLive()))
                                reportFor = null
                            }) {
                                androidx.compose.material3.Text(
                                    stringResource(if (site.useLive()) dev.lilrajoo.kansho.i18n.KSR.strings.website_view_list else dev.lilrajoo.kansho.i18n.KSR.strings.website_view_live),
                                )
                            }
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { reportFor = null }) {
                            androidx.compose.material3.Text(stringResource(MR.strings.action_ok))
                        }
                    },
                )
            }
            // <-- KANSHO

            when (val dialog = state.dialog) {
                is SourcesScreenModel.Dialog.SourceLongClick -> {
                    val source = dialog.source
                    SourceOptionsDialog(
                        source = source,
                        onClickPin = {
                            screenModel.togglePin(source)
                            screenModel.closeDialog()
                        },
                        onClickDisable = {
                            screenModel.toggleSource(source)
                            screenModel.closeDialog()
                        },
                        // SY -->
                        onClickSetCategories = {
                            screenModel.showSourceCategoriesDialog(source)
                        }.takeIf { state.categories.isNotEmpty() },
                        // SY <--
                        onDismiss = screenModel::closeDialog,
                        // KMK -->
                        onClickSettings = {
                            if (source.installedExtension !== null) {
                                navigator.push(ExtensionDetailsScreen(source.installedExtension!!.pkgName))
                            }
                            screenModel.closeDialog()
                        },
                        // KMK <--
                        // KANSHO -->
                        onClickReport = {
                            reportFor = uy.kohesive.injekt.Injekt.get<dev.lilrajoo.kansho.websource.WebsiteStore>()
                                .sites.value.firstOrNull { it.id == source.id }
                            screenModel.closeDialog()
                        }.takeIf { source.lang == dev.lilrajoo.kansho.websource.WebSource.WEBSITE_LANG },
                        onClickRemoveWebsite = {
                            uy.kohesive.injekt.Injekt.get<dev.lilrajoo.kansho.websource.WebsiteStore>().remove(source.id)
                            screenModel.closeDialog()
                        }.takeIf { source.lang == dev.lilrajoo.kansho.websource.WebSource.WEBSITE_LANG },
                        // <-- KANSHO
                    )
                }
                is SourcesScreenModel.Dialog.SourceCategories -> {
                    val source = dialog.source
                    SourceCategoriesDialog(
                        source = source,
                        categories = state.categories,
                        onClickCategories = { categories ->
                            screenModel.setSourceCategories(source, categories)
                            screenModel.closeDialog()
                        },
                        onDismissRequest = screenModel::closeDialog,
                    )
                }
                null -> Unit
            }

            val internalErrString = stringResource(MR.strings.internal_error)
            LaunchedEffect(Unit) {
                screenModel.events.collectLatest { event ->
                    when (event) {
                        SourcesScreenModel.Event.FailedFetchingSources -> {
                            launch { snackbarHostState.showSnackbar(internalErrString) }
                        }
                    }
                }
            }
        },
    )
}
