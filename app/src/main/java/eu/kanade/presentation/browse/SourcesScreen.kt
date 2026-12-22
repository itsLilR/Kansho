package eu.kanade.presentation.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import eu.kanade.domain.source.model.installedExtension
import eu.kanade.presentation.browse.components.BaseSourceItem
import eu.kanade.presentation.components.AnimatedFloatingSearchBox
import eu.kanade.presentation.components.SOURCE_SEARCH_BOX_HEIGHT
import eu.kanade.presentation.util.animateItemFastScroll
import eu.kanade.tachiyomi.ui.browse.source.SourcesScreenModel
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreenModel.Listing
import eu.kanade.tachiyomi.util.system.LocaleHelper
import kotlinx.collections.immutable.ImmutableList
import tachiyomi.domain.source.model.Pin
import tachiyomi.domain.source.model.Source
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.LabeledCheckbox
import tachiyomi.presentation.core.components.Scroller.STICKY_HEADER_KEY_PREFIX
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.theme.header
import tachiyomi.source.local.isLocal

@Composable
fun SourcesScreen(
    state: SourcesScreenModel.State,
    contentPadding: PaddingValues,
    onClickItem: (Source, Listing) -> Unit,
    onClickPin: (Source) -> Unit,
    onLongClickItem: (Source) -> Unit,
    // KANSHO -->
    onAddSite: (() -> Unit)? = null,
    onManageExtensions: () -> Unit = {},
    extensionUpdates: Int = 0,
    // <-- KANSHO
    // KMK -->
    @Suppress("UNUSED_PARAMETER") modifier: Modifier = Modifier,
    onChangeSearchQuery: (String?) -> Unit,
    // KMK <--
) {
    // KMK -->
    val lazyListState = rememberLazyListState()

    BackHandler(enabled = !state.searchQuery.isNullOrBlank()) {
        onChangeSearchQuery("")
    }
    // KMK <--

    when {
        state.isLoading -> LoadingScreen(Modifier.padding(contentPadding))
        // KMK -->
        state.searchQuery == null &&
            // KMK <--
            state.isEmpty -> EmptyScreen(
            MR.strings.source_empty_screen,
            modifier = Modifier.padding(contentPadding),
        )
        // KMK -->
        else -> Box(
            modifier = Modifier.padding(contentPadding),
        ) {
            val density = LocalDensity.current
            var searchBoxHeight by remember { mutableStateOf(SOURCE_SEARCH_BOX_HEIGHT) }

            FastScrollLazyColumn(
                state = lazyListState,
                contentPadding = PaddingValues(top = searchBoxHeight),
                // KMK <--
            ) {
                state.items.forEach { model ->
                    when (model) {
                        // KANSHO -->
                        is SourceUiModel.Section -> {
                            stickyHeader(
                                key = "$STICKY_HEADER_KEY_PREFIX-section-${model.sites}",
                                contentType = "header",
                            ) {
                                Text(
                                    text = stringResource(
                                        if (model.sites) dev.lilrajoo.kansho.i18n.KSR.strings.my_sources else MR.strings.label_extensions,
                                    ),
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.background)
                                        .fillMaxWidth()
                                        .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small),
                                    style = MaterialTheme.typography.header,
                                )
                            }
                            if (model.sites) {
                                if (onAddSite != null) {
                                    item(key = "kansho-add-site", contentType = "section-action") { AddSiteRow(onAddSite) }
                                }
                            } else {
                                item(key = "kansho-manage-extensions", contentType = "section-action") {
                                    ManageExtensionsRow(extensionUpdates, onManageExtensions)
                                }
                            }
                        }
                        // <-- KANSHO
                        is SourceUiModel.Header -> {
                            stickyHeader(
                                key = "$STICKY_HEADER_KEY_PREFIX-header-${model.hashCode()}",
                                contentType = "header",
                            ) {
                                SourceHeader(
                                    modifier = Modifier
                                        .animateItemFastScroll()
                                        .background(MaterialTheme.colorScheme.background)
                                        .fillMaxWidth(),
                                    language = model.language,
                                    // SY -->
                                    isCategory = model.isCategory,
                                    // SY <--
                                )
                            }
                        }
                        is SourceUiModel.Item -> {
                            item(
                                key = "source-${model.source.key()}",
                                contentType = "item",
                            ) {
                                SourceItem(
                                    modifier = Modifier.animateItemFastScroll(),
                                    source = model.source,
                                    // SY -->
                                    showLatest = state.showLatest,
                                    showPin = state.showPin, // KANSHO: pin beside each source, as in Mihon
                                    // SY <--
                                    // KANSHO -->
                                    lastUsed = state.lastUsed[model.source.id],
                                    mySources = state.mySources,
                                    // <-- KANSHO
                                    onClickItem = onClickItem,
                                    onLongClickItem = onLongClickItem,
                                    onClickPin = onClickPin,
                                )
                            }
                        }
                    }
                }
            }

            // KMK -->
            AnimatedFloatingSearchBox(
                listState = lazyListState,
                searchQuery = state.searchQuery,
                onChangeSearchQuery = onChangeSearchQuery,
                placeholderText = stringResource(KMR.strings.action_search_for_source),
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .padding(
                        horizontal = MaterialTheme.padding.medium,
                        vertical = MaterialTheme.padding.small,
                    )
                    .align(Alignment.TopCenter),
                onGloballyPositioned = { layoutCoordinates ->
                    searchBoxHeight = with(density) { layoutCoordinates.size.height.toDp() + 2 * MaterialTheme.padding.small }
                },
            )
            // KMK <--
        }
    }
}

@Composable
private fun SourceHeader(
    language: String,
    // SY -->
    isCategory: Boolean,
    // SY <--
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Text(
        // SY -->
        text = if (!isCategory) {
            LocaleHelper.getSourceDisplayName(language, context)
        } else {
            language
        },
        // SY <--
        modifier = modifier
            .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small),
        style = MaterialTheme.typography.header,
    )
}

@Composable
private fun SourceItem(
    source: Source,
    // SY -->
    showLatest: Boolean,
    showPin: Boolean,
    // SY <--
    onClickItem: (Source, Listing) -> Unit,
    onLongClickItem: (Source) -> Unit,
    onClickPin: (Source) -> Unit,
    modifier: Modifier = Modifier,
    // KANSHO -->
    lastUsed: Long? = null,
    mySources: Boolean = false,
    // <-- KANSHO
) {
    BaseSourceItem(
        modifier = modifier,
        source = source,
        onClickItem = { onClickItem(source, Listing.Popular) },
        onLongClickItem = { onLongClickItem(source) },
        // KANSHO -->
        content = if (mySources) {
            { s, _, _ -> MySourceText(s, lastUsed) }
        } else {
            defaultSourceContent
        },
        // <-- KANSHO
        action = {
            if (source.supportsLatest /* SY --> */ && showLatest /* SY <-- */) {
                TextButton(onClick = { onClickItem(source, Listing.Latest) }) {
                    Text(
                        text = stringResource(MR.strings.latest),
                        style = LocalTextStyle.current.copy(
                            color = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
            // SY -->
            if (showPin) {
                SourcePinButton(
                    isPinned = Pin.Pinned in source.pin,
                    onClick = { onClickPin(source) },
                )
            }
            // SY <--
        },
    )
}

@Composable
private fun SourcePinButton(
    isPinned: Boolean,
    onClick: () -> Unit,
) {
    val icon = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin
    val tint = if (isPinned) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onBackground.copy(
            alpha = SECONDARY_ALPHA,
        )
    }
    val description = if (isPinned) MR.strings.action_unpin else MR.strings.action_pin
    IconButton(onClick = onClick) {
        Icon(
            imageVector = icon,
            tint = tint,
            contentDescription = stringResource(description),
        )
    }
}

@Composable
fun SourceOptionsDialog(
    source: Source,
    onClickPin: () -> Unit,
    onClickDisable: () -> Unit,
    // SY -->
    onClickSetCategories: (() -> Unit)?,
    // SY <--
    onDismiss: () -> Unit,
    // KMK -->
    onClickSettings: (() -> Unit)? = null,
    // KMK <--
    // KANSHO -->
    onClickReport: (() -> Unit)? = null,
    onClickRemoveWebsite: (() -> Unit)? = null,
    // <-- KANSHO
) {
    AlertDialog(
        title = {
            Text(text = source.visualName)
        },
        text = {
            Column {
                val textId = if (Pin.Pinned in source.pin) MR.strings.action_unpin else MR.strings.action_pin
                Text(
                    text = stringResource(textId),
                    modifier = Modifier
                        .clickable(onClick = onClickPin)
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                )
                if (!source.isLocal()) {
                    Text(
                        text = stringResource(MR.strings.action_disable),
                        modifier = Modifier
                            .clickable(onClick = onClickDisable)
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                    )
                }
                // SY -->
                if (onClickSetCategories != null) {
                    Text(
                        text = stringResource(MR.strings.categories),
                        modifier = Modifier
                            .clickable(onClick = onClickSetCategories)
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                    )
                }
                // SY <--
                // KMK -->
                if (onClickSettings != null &&
                    source.installedExtension !== null &&
                    !source.isLocal()
                ) {
                    Text(
                        text = stringResource(MR.strings.label_extension_info),
                        modifier = Modifier
                            .clickable(onClick = onClickSettings)
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                    )
                }
                // KMK <--
                // KANSHO -->
                if (onClickReport != null) {
                    Text(
                        text = stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.website_report),
                        modifier = Modifier.clickable(onClick = onClickReport).fillMaxWidth().padding(vertical = 16.dp),
                    )
                }
                if (onClickRemoveWebsite != null) {
                    Text(
                        text = stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.website_remove),
                        modifier = Modifier.clickable(onClick = onClickRemoveWebsite).fillMaxWidth().padding(vertical = 16.dp),
                    )
                }
                // <-- KANSHO
            }
        },
        onDismissRequest = onDismiss,
        confirmButton = {},
    )
}

sealed interface SourceUiModel {
    // KANSHO -->
    /** The two halves of the Extensions tab: installed extensions, then the sites the user added. */
    data class Section(val sites: Boolean) : SourceUiModel
    // <-- KANSHO
    data class Item(val source: Source) : SourceUiModel
    data class Header(val language: String, val isCategory: Boolean) : SourceUiModel
}

// SY -->
@Composable
fun SourceCategoriesDialog(
    source: Source,
    categories: ImmutableList<String>,
    onClickCategories: (List<String>) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val newCategories = remember(source) {
        mutableStateListOf<String>().also { it += source.categories }
    }
    AlertDialog(
        title = {
            Text(text = source.visualName)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                categories.forEach { category ->
                    LabeledCheckbox(
                        label = category,
                        checked = category in newCategories,
                        onCheckedChange = {
                            if (it) {
                                newCategories += category
                            } else {
                                newCategories -= category
                            }
                        },
                    )
                }
            }
        },
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(onClick = { onClickCategories(newCategories.toList()) }) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
    )
}
// SY <--

// KANSHO -->
/** The default text block of a source row (name, language, flags). */
private val defaultSourceContent = eu.kanade.presentation.browse.components.defaultSourceContent

@Composable
private fun ManageExtensionsRow(updates: Int, onClick: () -> Unit) {
    androidx.compose.material3.ListItem(
        headlineContent = { Text(stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.extensions_manage)) },
        supportingContent = {
            Text(
                if (updates > 0) {
                    stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.extensions_manage_updates, updates)
                } else {
                    stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.extensions_manage_summary)
                },
                color = if (updates > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        leadingContent = { Icon(Icons.Outlined.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun AddSiteRow(onClick: () -> Unit) {
    androidx.compose.material3.ListItem(
        headlineContent = { Text(stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.source_add_site)) },
        supportingContent = { Text(stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.source_add_site_summary)) },
        leadingContent = { Icon(Icons.Outlined.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** Name, then a small "Site" or language tag and when the source was last used. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.MySourceText(source: Source, lastUsed: Long?) {
    val context = LocalContext.current
    val tag = if (source.lang == dev.lilrajoo.kansho.websource.WebSource.WEBSITE_LANG) {
        stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.source_tag_site)
    } else {
        LocaleHelper.getSourceDisplayName(source.lang, context)
    }
    val whenUsed = lastUsed?.let {
        android.text.format.DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()
    }
    Column(Modifier.padding(horizontal = MaterialTheme.padding.medium).weight(1f)) {
        Text(
            text = source.name + (source.installedExtension?.let { e -> " (${e.name})".takeIf { e.name != source.name } } ?: ""),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = listOfNotNull(tag, whenUsed).joinToString(" · "),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
// <-- KANSHO
