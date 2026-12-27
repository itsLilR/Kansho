package dev.lilrajoo.kansho

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.library.components.CommonMangaItemDefaults
import eu.kanade.presentation.manga.components.CoverPlaceholderColor
import eu.kanade.presentation.manga.components.MangaCover
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.util.plus

// KANSHO -->
// Gently pulsing blocks in the shape of the content that is still loading.

private const val PLACEHOLDER_GRID_ITEMS = 30
private const val PLACEHOLDER_ROW_ITEMS = 8

/** One pulse for a whole grid or row, read at draw time so nothing recomposes. */
@Composable
private fun Modifier.loadingPulse(): Modifier {
    val alpha by rememberInfiniteTransition(label = "placeholder").animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 800), RepeatMode.Reverse),
        label = "placeholderAlpha",
    )
    return graphicsLayer { this.alpha = alpha }
        .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
}

@Composable
private fun Block(modifier: Modifier, shape: Shape = MaterialTheme.shapes.extraSmall) {
    Box(modifier.clip(shape).background(CoverPlaceholderColor))
}

/** Text lines: [lines] rows of [lineHeight] each, the last one shorter. */
@Composable
private fun TextLines(lines: Int, lineHeight: Dp, modifier: Modifier = Modifier) {
    Column(modifier) {
        repeat(lines) { line ->
            Block(
                Modifier
                    .fillMaxWidth(if (line == lines - 1) 0.6f else 1f)
                    .height(lineHeight)
                    .padding(vertical = 3.dp),
            )
        }
    }
}

/** Matches the Browse source grid or list for the chosen [displayMode]. */
@Composable
fun BrowseSourcePlaceholder(
    displayMode: LibraryDisplayMode,
    columns: GridCells,
    entries: Int,
    topBarHeight: Int,
    contentPadding: PaddingValues,
) {
    if (displayMode == LibraryDisplayMode.List) {
        ListPlaceholder(entries, topBarHeight, contentPadding)
        return
    }
    val withTitle = displayMode != LibraryDisplayMode.CompactGrid && displayMode != LibraryDisplayMode.CoverOnlyGrid
    LazyVerticalGrid(
        columns = columns,
        modifier = Modifier.loadingPulse(),
        contentPadding = contentPadding + PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(CommonMangaItemDefaults.GridVerticalSpacer),
        horizontalArrangement = Arrangement.spacedBy(CommonMangaItemDefaults.GridHorizontalSpacer),
        userScrollEnabled = false,
    ) {
        items(PLACEHOLDER_GRID_ITEMS) {
            CardPlaceholder(titleLines = if (withTitle) 2 else 0)
        }
    }
}

@Composable
private fun CardPlaceholder(titleLines: Int, modifier: Modifier = Modifier) {
    Column(modifier.padding(4.dp)) {
        Block(Modifier.fillMaxWidth().aspectRatio(MangaCover.Book.ratio))
        if (titleLines > 0) {
            val lineHeight = with(LocalDensity.current) { 18.sp.toDp() }
            TextLines(titleLines, lineHeight, Modifier.padding(4.dp))
        }
    }
}

@Composable
private fun ListPlaceholder(entries: Int, topBarHeight: Int, contentPadding: PaddingValues) {
    BoxWithConstraints {
        val density = LocalDensity.current
        val containerHeight = with(density) { maxHeight.roundToPx() } - topBarHeight
        val rowHeight = if (entries == 0) {
            76.dp
        } else {
            with(density) { (containerHeight / entries).toDp() } - (3 / entries).dp
        }
        LazyColumn(
            modifier = Modifier.loadingPulse(),
            contentPadding = contentPadding + PaddingValues(vertical = 8.dp),
            userScrollEnabled = false,
        ) {
            items(PLACEHOLDER_GRID_ITEMS) {
                Row(
                    Modifier.height(rowHeight).padding(horizontal = 16.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Block(Modifier.fillMaxHeight().aspectRatio(MangaCover.Book.ratio))
                    TextLines(1, 20.dp, Modifier.padding(horizontal = 16.dp).weight(1f))
                }
            }
        }
    }
}

/** Matches a global search card row. */
@Composable
fun SearchRowPlaceholder() {
    LazyRow(
        modifier = Modifier.loadingPulse(),
        contentPadding = PaddingValues(MaterialTheme.padding.small),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
        userScrollEnabled = false,
    ) {
        items(PLACEHOLDER_ROW_ITEMS) {
            CardPlaceholder(titleLines = 2, modifier = Modifier.width(96.dp))
        }
    }
}

/** Matches a Discover poster row. */
@Composable
fun PosterRowPlaceholder() {
    val lineHeight = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }
    LazyRow(
        modifier = Modifier.loadingPulse(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        userScrollEnabled = false,
    ) {
        items(PLACEHOLDER_ROW_ITEMS) {
            Column(Modifier.width(110.dp)) {
                Block(Modifier.fillMaxWidth().aspectRatio(MangaCover.Book.ratio), RoundedCornerShape(8.dp))
                TextLines(2, lineHeight)
            }
        }
    }
}
// <-- KANSHO
