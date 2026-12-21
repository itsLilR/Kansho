package dev.lilrajoo.kansho.library

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import eu.kanade.tachiyomi.data.download.DownloadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.LocalSource
import tachiyomi.source.local.io.LocalSourceFileSystem
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

// KANSHO -->
/** Names and picks the cached frame files; kept free of Android types so it can be unit tested. */
object ResumeFrameFiles {
    /** Frames are keyed by episode and the 10-second slot of the resume position. */
    fun name(episodeId: Long, positionMs: Long) = "${episodeId}_${positionMs / BUCKET_MS}.jpg"

    fun episodeOf(fileName: String): Long? = fileName.substringBefore('_').toLongOrNull()

    /** The newest cached file for the episode, whatever position it was taken at. */
    fun latestFor(episodeId: Long, files: List<File>): File? =
        files.filter { episodeOf(it.name) == episodeId }.maxByOrNull { it.lastModified() }

    const val BUCKET_MS = 10_000L
}

/**
 * A still from the video at the resume position, for Continue Watching cards. Frames come from a
 * downloaded or local file (nothing is fetched from the network) and are cached as small JPEGs; with
 * no file and no cached frame the card keeps its cover.
 */
object ResumeFrames {
    private const val MAX_FILES = 60
    private const val WIDTH = 480

    private fun dir(context: Context) = File(context.cacheDir, "resume_frames").apply { mkdirs() }

    /** Null when there's no frame to show. Never throws. */
    suspend fun frameFor(context: Context, item: ContinueWatchingItem): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = dir(context)
            val exact = File(dir, ResumeFrameFiles.name(item.episodeId, item.positionMs))
            if (exact.exists()) return@runCatching exact

            val extracted = videoUri(context, item)?.let { extract(context, it, item.positionMs, exact) }
            if (extracted != null) {
                trim(dir)
                extracted
            } else {
                // The file is gone (or never was here): an older frame of the same episode still beats the cover.
                ResumeFrameFiles.latestFor(item.episodeId, dir.listFiles().orEmpty().toList())
            }
        }.getOrNull()
    }

    private suspend fun videoUri(context: Context, item: ContinueWatchingItem): Uri? {
        val anime = Injekt.get<GetManga>().await(item.mangaId) ?: return null
        val episode = Injekt.get<GetChapter>().await(item.episodeId) ?: return null
        val source = Injekt.get<SourceManager>().get(anime.source)
        if (source is LocalSource) {
            val (animeDir, episodeName) = episode.url.split('/', limit = 2).takeIf { it.size == 2 } ?: return null
            return Injekt.get<LocalSourceFileSystem>().getBaseDirectory()
                ?.findFile(animeDir)?.findFile(episodeName)?.uri
        }
        if (source == null) return null
        val downloads = Injekt.get<DownloadManager>()
        val downloaded = downloads.isEpisodeDownloaded(
            episode.name,
            episode.scanlator,
            anime.ogTitle,
            anime.source,
            skipCache = true,
        )
        if (!downloaded) return null
        return Uri.parse(downloads.buildVideo(source, anime, episode).videoUrl)
    }

    private fun extract(context: Context, uri: Uri, positionMs: Long, out: File): File? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(positionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            val scaled = if (frame.width > WIDTH) {
                Bitmap.createScaledBitmap(frame, WIDTH, frame.height * WIDTH / frame.width, true)
            } else {
                frame
            }
            out.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            // Keep just the latest frame of each episode.
            out.parentFile?.listFiles()?.filter {
                it != out && ResumeFrameFiles.episodeOf(it.name) == ResumeFrameFiles.episodeOf(out.name)
            }?.forEach { it.delete() }
            return out
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun trim(dir: File) {
        val files = dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }
        files.drop(MAX_FILES).forEach { it.delete() }
    }
}
// <-- KANSHO
