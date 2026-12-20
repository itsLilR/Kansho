package tachiyomi.presentation.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import coil3.annotation.ExperimentalCoilApi
import coil3.asDrawable
import coil3.executeBlocking
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import dev.lilrajoo.kansho.i18n.KSR
import kotlinx.coroutines.flow.map
import tachiyomi.core.common.Constants
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.updates.interactor.GetUpdates
import tachiyomi.domain.updates.model.UpdatesWithRelations
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
private data class ShowUpdate(
    val mangaId: Long,
    val title: String,
    val episode: String,
    val ago: String,
    val cover: Bitmap?,
)

private data class WidgetData(val count: Int, val shows: List<ShowUpdate>)

/** Shows with new episodes: 2x2 count + two posters, 4x2 poster row with badges, 4x4 list. */
class KanshoUpdatesWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val getUpdates = Injekt.get<GetUpdates>()
        provideContent {
            val flow = remember {
                getUpdates.subscribe(false, BaseUpdatesGridGlanceWidget.DateLimit.toEpochMilli())
                    .map { prepare(context, it) }
            }
            val data by flow.collectAsState(initial = null)
            Root(data)
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    private suspend fun prepare(context: Context, raw: List<UpdatesWithRelations>): WidgetData = withIOContext {
        val distinct = raw.distinctBy { it.mangaId }
        val shows = distinct.take(8).map { u ->
            val request = ImageRequest.Builder(context)
                .data(
                    MangaCover(
                        mangaId = u.mangaId,
                        sourceId = u.sourceId,
                        isMangaFavorite = true,
                        ogUrl = u.coverData.url,
                        lastModified = u.coverData.lastModified,
                    ),
                )
                .memoryCachePolicy(CachePolicy.DISABLED)
                .precision(Precision.EXACT)
                .size(174, 261)
                .scale(Scale.FILL)
                .build()
            val bitmap = context.imageLoader.executeBlocking(request).image?.asDrawable(context.resources)?.toBitmap()
            val num = Regex("""\d+(\.\d+)?""").find(u.chapterName)?.value ?: u.chapterName
            ShowUpdate(
                u.mangaId,
                u.mangaTitle,
                context.stringResource(KSR.strings.widget_new_episode, num),
                DateUtils.getRelativeTimeSpanString(u.dateFetch, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
                bitmap,
            )
        }
        WidgetData(distinct.size, shows)
    }
}

private val onSurface = ColorProvider(R.color.appwidget_on_secondary_container)
private val accent = ColorProvider(R.color.kansho_widget_primary)

@Composable
private fun Root(data: WidgetData?) {
    val size = LocalSize.current
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.appwidget_background))
            .appWidgetBackground(),
    ) {
        if (data == null || data.shows.isEmpty()) {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(context.stringResource(KSR.strings.widget_nothing_new), style = TextStyle(color = onSurface))
            }
        } else if (size.height < 130.dp) {
            Compact(data, size)
        } else if (size.width < 200.dp) {
            Small(data)
        } else if (size.height < 230.dp) {
            PosterRow(data, size)
        } else {
            ListView(data)
        }
    }
}

@Composable
private fun openAction(show: ShowUpdate): androidx.glance.action.Action {
    val intent = Intent(LocalContext.current, Class.forName(Constants.MAIN_ACTIVITY)).apply {
        action = Constants.SHORTCUT_ANIME
        putExtra(Constants.ANIME_EXTRA, show.mangaId)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // https://issuetracker.google.com/issues/238793260
        addCategory(show.mangaId.toString())
    }
    return actionStartActivity(intent)
}

@Composable
private fun Header(data: WidgetData) {
    Row(GlanceModifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            LocalContext.current.stringResource(KSR.strings.widget_updates_count, data.count),
            style = TextStyle(color = onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp),
            modifier = GlanceModifier.defaultWeight(),
        )
        Text(
            "\u27F3",
            style = TextStyle(color = accent, fontSize = 20.sp),
            modifier = GlanceModifier.clickable(actionRunCallback<RefreshCallback>()).padding(4.dp),
        )
    }
}

@Composable
private fun Poster(show: ShowUpdate, modifier: GlanceModifier, badge: Boolean) {
    Box(modifier = modifier.clickable(openAction(show)).cornerRadius(12.dp), contentAlignment = Alignment.BottomStart) {
        val provider = if (show.cover != null) ImageProvider(show.cover) else ImageProvider(R.drawable.appwidget_cover_error)
        Image(provider, null, GlanceModifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (badge) {
            Text(
                show.episode,
                style = TextStyle(color = ColorProvider(R.color.kansho_widget_on_primary), fontSize = 10.sp, fontWeight = FontWeight.Medium),
                modifier = GlanceModifier.padding(4.dp).background(accent).padding(horizontal = 6.dp, vertical = 2.dp).cornerRadius(8.dp),
            )
        }
    }
}

/** 2x2: the count and the top two posters. */
@Composable
private fun Small(data: WidgetData) {
    Column(GlanceModifier.fillMaxSize()) {
        Header(data)
        Row(GlanceModifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
            data.shows.take(2).forEach {
                Poster(it, GlanceModifier.defaultWeight().fillMaxSize().padding(2.dp), badge = false)
            }
        }
    }
}

/** Short and wide: header-less poster strip. */
@Composable
private fun Compact(data: WidgetData, size: DpSize) {
    val n = (size.width.value / 70).toInt().coerceIn(2, 6)
    Row(GlanceModifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        data.shows.take(n).forEach {
            Poster(it, GlanceModifier.defaultWeight().fillMaxSize().padding(horizontal = 3.dp), badge = true)
        }
    }
}

/** 4x2: header and a row of posters with badges. */
@Composable
private fun PosterRow(data: WidgetData, size: DpSize) {
    val n = (size.width.value / 76).toInt().coerceIn(3, 6)
    Column(GlanceModifier.fillMaxSize()) {
        Header(data)
        Row(GlanceModifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
            data.shows.take(n).forEach {
                Poster(it, GlanceModifier.defaultWeight().fillMaxSize().padding(horizontal = 3.dp), badge = true)
            }
        }
    }
}

/** 4x4: scrolling list with poster, title, badge and time ago. */
@Composable
private fun ListView(data: WidgetData) {
    Column(GlanceModifier.fillMaxSize()) {
        Header(data)
        LazyColumn(GlanceModifier.fillMaxSize().padding(horizontal = 8.dp)) {
            items(data.shows, itemId = { it.mangaId }) { show ->
                Row(
                    GlanceModifier.fillMaxWidth().padding(vertical = 4.dp).clickable(openAction(show)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Poster(show, GlanceModifier.size(width = 44.dp, height = 64.dp), badge = false)
                    Spacer(GlanceModifier.width(10.dp))
                    Column(GlanceModifier.defaultWeight()) {
                        Text(show.title, maxLines = 2, style = TextStyle(color = onSurface, fontWeight = FontWeight.Medium, fontSize = 14.sp))
                        Text(show.episode + " \u00b7 " + show.ago, style = TextStyle(color = accent, fontSize = 12.sp))
                    }
                }
            }
        }
    }
}

class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        KanshoUpdatesWidget().updateAll(context)
    }
}
// <-- KANSHO
