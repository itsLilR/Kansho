package dev.lilrajoo.kansho.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import eu.kanade.presentation.util.formatChapterNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
/**
 * "From History": watched entries whose title matches the Library search, shown above the library results.
 * Tapping one calls [onClick]; the caller decides whether that resumes playback or opens the entry.
 */
@Composable
fun HistorySearchSection(
    query: String,
    onClick: (HistoryWithRelations) -> Unit,
    modifier: Modifier = Modifier,
) {
    val matches by produceState(emptyList<HistoryWithRelations>(), query) {
        val q = query.trim()
        if (q.isEmpty()) {
            value = emptyList()
            return@produceState
        }
        delay(300) // the library search is debounced too
        Injekt.get<GetHistory>().subscribe(q, null, null, null)
            .map { list -> list.distinctBy { it.mangaId }.take(MAX_SHOWN) }
            .catch { emit(emptyList()) }
            .flowOn(Dispatchers.IO)
            .collectLatest { value = it }
    }
    if (matches.isEmpty()) return

    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(KSR.strings.search_from_history),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Column(Modifier.heightIn(max = 168.dp).verticalScroll(rememberScrollState())) {
            matches.forEach { item ->
                Column(
                    Modifier.fillMaxWidth().clickable { onClick(item) }.padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(KSR.strings.row_episode, formatChapterNumber(item.chapterNumber)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private const val MAX_SHOWN = 5
// <-- KANSHO
