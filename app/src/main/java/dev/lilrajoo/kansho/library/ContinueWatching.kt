package dev.lilrajoo.kansho.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import coil3.compose.AsyncImage
import dev.lilrajoo.kansho.i18n.KSR
import eu.kanade.presentation.manga.components.MangaCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import tachiyomi.domain.manga.model.MangaCover as DomainMangaCover

// KANSHO -->
/** One card in the Library's "Continue Watching" row. */
data class ContinueWatchingItem(
    val mangaId: Long,
    val episodeId: Long,
    val title: String,
    val cover: DomainMangaCover,
    val episodeNumber: Double,
    /** 0f..1f; 0 for an episode that hasn't been started. */
    val progress: Float,
    /** Resume position in ms. */
    val positionMs: Long,
    /** When the show was last watched; used to un-hide it after the next watch. */
    val watchedAt: Long,
)

/**
 * Shows you're partway through: the latest history entry per show, where that episode is started but not
 * finished, or finished with more episodes after it. Newest first, at most [MAX_ITEMS].
 */
class ContinueWatching(
    private val historyRepository: HistoryRepository,
    private val getNextChapters: GetNextChapters,
    preferenceStore: PreferenceStore,
) {
    private val hiddenPref = preferenceStore.getStringSet("kansho_continue_watching_hidden", emptySet())

    fun items() = combine(
        historyRepository.getHistory("", null, null, null),
        hiddenPref.changes(),
    ) { history, hidden ->
        val hiddenAt = hidden.mapNotNull {
            val (id, at) = it.split(':').takeIf { p -> p.size == 2 } ?: return@mapNotNull null
            (id.toLongOrNull() ?: return@mapNotNull null) to (at.toLongOrNull() ?: return@mapNotNull null)
        }.toMap()

        history
            .groupBy { it.mangaId }
            .mapNotNull { (_, entries) -> entries.maxByOrNull { it.readAt?.time ?: 0L } }
            .filter { h ->
                val watchedAt = h.readAt?.time ?: 0L
                val partial = !h.read && h.lastPageRead > 0
                val finishedWithMore = h.read && h.unreadCount > 0
                (partial || finishedWithMore) && watchedAt > (hiddenAt[h.mangaId] ?: -1L)
            }
            .sortedByDescending { it.readAt?.time ?: 0L }
            .let { candidates ->
                // Stop resolving episodes once the row is full: history emits on every progress save.
                val out = ArrayList<ContinueWatchingItem>()
                for (h in candidates) {
                    if (out.size >= MAX_ITEMS) break
                    // Same lookup as the Updates-tab resume: the episode itself while unfinished, else the next one.
                    val target = getNextChapters.await(h.mangaId, h.chapterId, onlyUnread = false).firstOrNull()
                        ?: continue
                    out += ContinueWatchingItem(
                        mangaId = h.mangaId,
                        episodeId = target.id,
                        title = h.title,
                        cover = h.coverData,
                        episodeNumber = target.chapterNumber,
                        progress = if (target.totalPages > 0) {
                            (target.lastPageRead.toFloat() / target.totalPages).coerceIn(0f, 1f)
                        } else {
                            0f
                        },
                        positionMs = target.lastPageRead,
                        watchedAt = h.readAt?.time ?: 0L,
                    )
                }
                out as List<ContinueWatchingItem>
            }
    }.flowOn(Dispatchers.IO)

    fun hide(item: ContinueWatchingItem) {
        val current = hiddenPref.get().filterNot { it.startsWith("${item.mangaId}:") }
        hiddenPref.set((current + "${item.mangaId}:${item.watchedAt}").toSet())
    }

    companion object {
        const val MAX_ITEMS = 15
    }
}

class ContinueWatchingScreenModel(
    private val continueWatching: ContinueWatching = Injekt.get(),
) : StateScreenModel<List<ContinueWatchingItem>>(emptyList()) {
    init {
        continueWatching.items().onEach { mutableState.value = it }.launchIn(screenModelScope)
    }

    fun remove(item: ContinueWatchingItem) = continueWatching.hide(item)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingRow(
    items: List<ContinueWatchingItem>,
    onClick: (ContinueWatchingItem) -> Unit,
    onRemove: (ContinueWatchingItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        Text(
            text = stringResource(KSR.strings.continue_watching),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items, key = { it.mangaId }) { item ->
                var menu by remember { mutableStateOf(false) }
                Box {
                    Column(
                        Modifier
                            .width(88.dp)
                            .combinedClickable(onClick = { onClick(item) }, onLongClick = { menu = true }),
                    ) {
                        // A still at the resume position when there is a file to take it from.
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val frame by produceState<File?>(null, item.episodeId, item.positionMs / ResumeFrameFiles.BUCKET_MS) {
                            value = ResumeFrames.frameFor(context, item)
                        }
                        val shown = frame
                        if (shown != null) {
                            AsyncImage(
                                model = shown,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.small),
                            )
                        } else {
                            MangaCover.Square(
                                data = item.cover,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (item.progress > 0f) {
                            LinearProgressIndicator(
                                progress = { item.progress },
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            )
                        } else {
                            // As tall as the bar, so the titles line up.
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                KSR.strings.continue_watching_episode,
                                item.episodeNumber.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(KSR.strings.continue_watching_remove)) },
                            onClick = {
                                menu = false
                                onRemove(item)
                            },
                        )
                    }
                }
            }
        }
    }
}
// <-- KANSHO
