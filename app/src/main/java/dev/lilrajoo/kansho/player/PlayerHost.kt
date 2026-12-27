package dev.lilrajoo.kansho.player

import android.app.Application
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.data.database.models.Episode
import eu.kanade.tachiyomi.ui.player.PlayerViewModel.Event
import eu.kanade.tachiyomi.ui.player.VideoTrack
import `is`.xyz.mpv.MPV
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.flow.StateFlow
import tachiyomi.domain.anime.model.Anime

/**
 * What Kanshō's player features need from Anikku's player. The player implements it in one block,
 * so an Anikku update only ever has to be fitted to Kanshō there.
 */
interface PlayerHost {
    val context: Application
    val mpv: MPV
    val scope: CoroutineScope
    val events: SendChannel<Event>

    val anime: Anime?
    val currentAnime: StateFlow<Anime?>
    val currentEpisode: StateFlow<Episode?>
    val currentSource: StateFlow<AnimeSource?>
    val currentVideo: StateFlow<Video?>
    val currentPlaylist: StateFlow<List<Episode>>
    val standalone: StateFlow<StandalonePlay?>
    val isLoadingEpisode: StateFlow<Boolean>
    val externalSubtitleTracks: StateFlow<List<VideoTrack.External>>
    val pos: Int?
    val duration: Int?
    val incognitoMode: Boolean
    val introSkipEnabled: Boolean

    /** The sleep timer is set to stop at the end of this episode. */
    val sleepArmed: Boolean

    fun seekTo(seconds: Int)

    /** Loads the playing [video] again, from where it is. */
    fun reload(video: Video)
    fun selectSub(track: VideoTrack)
    fun selectAudio(track: VideoTrack)
    fun addSubtitleTrack(track: VideoTrack.External)
    fun updateSubtitleTrackAt(index: Int, transform: (VideoTrack.External) -> VideoTrack.External)
    fun onTrackLoadedFailure(url: String)
    fun currentEpisodeIndex(): Int
    fun changeEpisode(previous: Boolean, autoPlay: Boolean)

    /** Marks [episode] watched and saves it, unless it already was. */
    fun completeEpisode(episode: Episode)

    /** A browser video reached [position] seconds. */
    fun onPageSecond(position: Int)
}
