/*
 * Copyright 2024 Abdallah Mehiz
 * https://github.com/abdallahmehiz/mpvKt
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/*
 * Code is a mix between PlayerViewModel from mpvKt and the former
 * PlayerViewModel from Aniyomi.
 */

package eu.kanade.tachiyomi.ui.player

import android.app.Application
import android.net.Uri
import android.text.format.DateUtils
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import animiru.feature.mpvfiles.MpvConfig.Companion.MPV_DIR
import com.yubyf.truetypeparser.TTFFile
import dev.icerock.moko.resources.StringResource
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.player.BurnedInSubtitles
import dev.lilrajoo.kansho.player.LocalSubtitles
import dev.lilrajoo.kansho.player.OnlineSubtitle
import dev.lilrajoo.kansho.player.OnlineSubtitles
import dev.lilrajoo.kansho.player.PlayerMemory
import dev.lilrajoo.kansho.player.PlayerMemoryPreferences
import dev.lilrajoo.kansho.player.SoundSampler
import dev.lilrajoo.kansho.player.StandalonePlay
import dev.lilrajoo.kansho.player.StandalonePositions
import dev.lilrajoo.kansho.player.SubtitleMatcher
import dev.lilrajoo.kansho.player.SubtitleQuery
import dev.lilrajoo.kansho.player.SubtitleSync
import dev.lilrajoo.kansho.player.TitleMatch
import dev.lilrajoo.kansho.player.UpNext
import dev.lilrajoo.kansho.player.UpNextCard
import dev.lilrajoo.kansho.skipintro.IntroTimes
import dev.lilrajoo.kansho.skipintro.OnlineIntroTimes
import dev.lilrajoo.kansho.skipintro.SkipIntroPreferences
import dev.lilrajoo.kansho.skipintro.SkipKind
import dev.lilrajoo.kansho.skipintro.SkipPicker
import dev.lilrajoo.kansho.skipintro.SkipWindow
import eu.kanade.domain.anime.interactor.GetSeriesLanguage
import eu.kanade.domain.anime.interactor.SetAnimeViewerFlags
import eu.kanade.domain.anime.interactor.SetSeriesLanguage
import eu.kanade.domain.anime.interactor.rememberableLanguage
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.episode.model.toDbEpisode
import eu.kanade.domain.source.interactor.GetIncognitoState
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.util.parseCommaSeparatedList
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.ChapterType
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Hoster.Companion.toHosterList
import eu.kanade.tachiyomi.animesource.model.SerializableHoster.Companion.toHosterList
import eu.kanade.tachiyomi.animesource.model.TimeStamp
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.data.database.models.Episode
import eu.kanade.tachiyomi.data.database.models.toDomainEpisode
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.data.saver.Image
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.saver.Location
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeList
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.isNsfw
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.source.online.all.MergedSource
import eu.kanade.tachiyomi.ui.player.controls.components.IndexedSegment
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.getChangedAt
import eu.kanade.tachiyomi.ui.player.domain.AudioManager
import eu.kanade.tachiyomi.ui.player.domain.BrightnessManager
import eu.kanade.tachiyomi.ui.player.domain.TrackSelect
import eu.kanade.tachiyomi.ui.player.loader.EpisodeLoader
import eu.kanade.tachiyomi.ui.player.loader.HosterLoader
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import eu.kanade.tachiyomi.ui.player.utils.AniSkipApi
import eu.kanade.tachiyomi.ui.player.utils.ChapterUtils
import eu.kanade.tachiyomi.ui.player.utils.ChapterUtils.Companion.getStringRes
import eu.kanade.tachiyomi.ui.reader.SaveImageNotifier
import eu.kanade.tachiyomi.util.chapter.filterDownloaded
import eu.kanade.tachiyomi.util.chapter.removeDuplicates
import eu.kanade.tachiyomi.util.editBackground
import eu.kanade.tachiyomi.util.editCover
import eu.kanade.tachiyomi.util.editThumbnail
import eu.kanade.tachiyomi.util.lang.byteSize
import eu.kanade.tachiyomi.util.lang.takeBytes
import eu.kanade.tachiyomi.util.storage.DiskUtil
import eu.kanade.tachiyomi.util.storage.cacheImageDir
import eu.kanade.tachiyomi.util.system.connectivityManager
import exh.source.MERGED_SOURCE_ID
import `is`.xyz.mpv.MPV
import `is`.xyz.mpv.MPVNode
import `is`.xyz.mpv.Utils
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.anime.interactor.GetAnime
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.chapter.interactor.GetMergedChaptersByMangaId
import tachiyomi.domain.custombuttons.interactor.GetCustomButtons
import tachiyomi.domain.custombuttons.model.CustomButton
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.episode.interactor.UpdateEpisode
import tachiyomi.domain.episode.model.EpisodeUpdate
import tachiyomi.domain.episode.service.getEpisodeSort
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.history.interactor.UpsertHistory
import tachiyomi.domain.history.model.HistoryUpdate
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.interactor.GetMergedMangaById
import tachiyomi.domain.manga.interactor.GetMergedReferencesById
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.source.local.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.io.InputStream
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import eu.kanade.domain.track.interactor.TrackChapter as TrackEpisode
import tachiyomi.domain.episode.model.Episode as DomainEpisode

class PlayerViewModel @JvmOverloads constructor(
    private val context: Application,
    private val savedState: SavedStateHandle,
    private val json: Json = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
    private val downloadManager: DownloadManager = Injekt.get(),
    private val storageManager: StorageManager = Injekt.get(),
    private val imageSaver: ImageSaver = Injekt.get(),
    private val downloadPreferences: DownloadPreferences = Injekt.get(),
    private val trackPreferences: TrackPreferences = Injekt.get(),
    private val trackEpisode: TrackEpisode = Injekt.get(),
    private val getAnime: GetAnime = Injekt.get(),
    // KANSHO -->
    private val getSeriesLanguage: GetSeriesLanguage = Injekt.get(),
    private val setSeriesLanguage: SetSeriesLanguage = Injekt.get(),
    private val serverPrefs: dev.lilrajoo.kansho.servers.ServerPreferences = Injekt.get(),
    // <-- KANSHO
    private val getNextChapters: GetNextChapters = Injekt.get(),
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId = Injekt.get(),
    private val getCategories: GetCategories = Injekt.get(),
    private val getTracks: GetTracks = Injekt.get(),
    private val upsertHistory: UpsertHistory = Injekt.get(),
    private val updateEpisode: UpdateEpisode = Injekt.get(),
    private val setAnimeViewerFlags: SetAnimeViewerFlags = Injekt.get(),
    internal val playerPreferences: PlayerPreferences = Injekt.get(),
    private val audioPreferences: AudioPreferences = Injekt.get(),
    private val subtitlePreferences: SubtitlePreferences = Injekt.get(),
    private val gesturePreferences: GesturePreferences = Injekt.get(),
    private val basePreferences: BasePreferences = Injekt.get(),
    private val getCustomButtons: GetCustomButtons = Injekt.get(),
    private val trackSelect: TrackSelect = Injekt.get(),
    private val audioManager: AudioManager = Injekt.get(),
    brightnessManager: BrightnessManager = Injekt.get(),
    // SY -->
    uiPreferences: UiPreferences = Injekt.get(),
    private val getMergedMangaById: GetMergedMangaById = Injekt.get(),
    private val getMergedReferencesById: GetMergedReferencesById = Injekt.get(),
    private val getMergedChaptersByMangaId: GetMergedChaptersByMangaId = Injekt.get(),
    // SY <--
    // ANK -->
    private val getIncognitoState: GetIncognitoState = Injekt.get(),
    private val libraryPreferences: LibraryPreferences = Injekt.get(),
    private val syncPreferences: SyncPreferences = Injekt.get(),
    // ANK <--
) : AndroidViewModel(context) {

    val cachePath: String = context.applicationContext.cacheDir.path
    val mpv = MPV(context.applicationContext) {
        it.setOptionString("config", "yes")
        it.setOptionString("config-dir", context.filesDir.resolve(MPV_DIR).toString())
        it.setOptionString("gpu-shader-cache-dir", cachePath)
        it.setOptionString("icc-cache-dir", cachePath)
        it.setOptionString("keep-open", "yes")
    }

    private val _isStopped = MutableStateFlow(false)
    val isStopped = _isStopped.asStateFlow()

    private val _currentPlaylist = MutableStateFlow<ImmutableList<Episode>>(persistentListOf())
    val currentPlaylist = _currentPlaylist.asStateFlow()

    private val _hasPreviousEpisode = MutableStateFlow(false)
    val hasPreviousEpisode = _hasPreviousEpisode.asStateFlow()

    private val _hasNextEpisode = MutableStateFlow(false)
    val hasNextEpisode = _hasNextEpisode.asStateFlow()

    private val _currentEpisode = MutableStateFlow<Episode?>(null)
    val currentEpisode = _currentEpisode.asStateFlow()

    private val _currentAnime = MutableStateFlow<Anime?>(null)
    val currentAnime = _currentAnime.asStateFlow()

    /**
     * The anime loaded in the player. It can be null when instantiated for a short time.
     */
    val anime: Anime?
        get() = currentAnime.value

    private val _currentSource = MutableStateFlow<AnimeSource?>(null)
    val currentSource = _currentSource.asStateFlow()

    // ANK -->
    /** For Discord Rich Presence: the anime's id and whether its source is NSFW, see [isNsfw]. */
    @Volatile
    private var discordNsfw: Pair<Long, Boolean>? = null

    /**
     * Whether Discord Rich Presence must hide [animeId]. Worked out when the anime is loaded, because [isNsfw] can
     * wait on the database and the player builds its Discord data on the main thread. True until it's known.
     */
    fun isNsfwForDiscord(animeId: Long): Boolean = discordNsfw?.takeIf { it.first == animeId }?.second ?: true
    // ANK <--

    private val _isEpisodeOnline = MutableStateFlow(false)
    val isEpisodeOnline = _isEpisodeOnline.asStateFlow()

    private val _isLoadingEpisode = MutableStateFlow(false)
    val isLoadingEpisode = _isLoadingEpisode.asStateFlow()

    val mediaTitle = MutableStateFlow("")
    val animeTitle = MutableStateFlow("")

    val isLoading = MutableStateFlow(true)
    val hasLoadedTracks = MutableStateFlow(false)
    val hasLoadedSubs = MutableStateFlow(false)
    val hasLoadedAudio = MutableStateFlow(false)

    private val _externalSubtitleTracks = MutableStateFlow<List<VideoTrack.External>>(emptyList())
    val externalSubtitleTracks = _externalSubtitleTracks.asStateFlow()

    private val _externalAudioTracks = MutableStateFlow<List<VideoTrack.External>>(emptyList())
    val externalAudioTracks = _externalAudioTracks.asStateFlow()

    val isCasting = MutableStateFlow(false)
    // ANK -->
    private var castPos: Int = 0
    // ANK <--

    private val _hosterList = MutableStateFlow<List<Hoster>>(emptyList())
    val hosterList = _hosterList.asStateFlow()
    private val _isLoadingHosters = MutableStateFlow(true)
    val isLoadingHosters = _isLoadingHosters.asStateFlow()
    private val _hosterState = MutableStateFlow<List<HosterState>>(emptyList())
    val hosterState = _hosterState.asStateFlow()
    private val _hosterExpandedList = MutableStateFlow<List<Boolean>>(emptyList())
    val hosterExpandedList = _hosterExpandedList.asStateFlow()
    private val _selectedHosterVideoIndex = MutableStateFlow(Pair(-1, -1))
    val selectedHosterVideoIndex = _selectedHosterVideoIndex.asStateFlow()
    private val _currentVideo = MutableStateFlow<Video?>(null)
    val currentVideo = _currentVideo.asStateFlow()

    private val _pausedState = MutableStateFlow<Boolean?>(false)
    val pausedState = _pausedState.asStateFlow()

    private val netflixTimeout = MutableStateFlow<Int?>(null)

    // Start mpvKt

    private val _customButtons = MutableStateFlow<ImmutableList<CustomButton>>(persistentListOf())
    val customButtons = _customButtons.asStateFlow()

    private val _primaryButtonTitle = MutableStateFlow("")
    val primaryButtonTitle = _primaryButtonTitle.asStateFlow()

    private val _primaryButton = MutableStateFlow<CustomButton?>(null)
    val primaryButton = _primaryButton.asStateFlow()

    val paused by mpv.propFlow<Boolean>("pause").collectAsState(viewModelScope)
    val pos by mpv.propFlow<Int>("time-pos").collectAsState(viewModelScope)
    val duration by mpv.propFlow<Int>("duration").collectAsState(viewModelScope)

    val currentVolume = MutableStateFlow(audioManager.getVolume())
    private val volumeBoostCap by mpv.propFlow<Int>("volume-max").collectAsState(viewModelScope)

    val subtitleTracks = mpv.propFlow<MPVNode>("track-list")
        .map { node ->
            (
                node?.toObject<List<TrackNode>>(json)
                    ?.filter { it.isSubtitle }
                    ?.filterNot { it.title?.startsWith(VideoTrack.TRACK_TITLE_TAG) == true }
                    ?: persistentListOf()
                ).toImmutableList()
        }

    val audioTracks = mpv.propFlow<MPVNode>("track-list")
        .map { node ->
            (
                node?.toObject<List<TrackNode>>(json)
                    ?.filter { it.isAudio }
                    ?.filterNot { it.title?.startsWith(VideoTrack.TRACK_TITLE_TAG) == true }
                    ?: persistentListOf()
                ).toImmutableList()
        }

    val chapters = mpv.propFlow<MPVNode>("chapter-list")
        .map { (it?.toObject<List<ChapterNode>>(json) ?: persistentListOf()).map { it.toSegment() }.toImmutableList() }

    private val _skipIntroText = MutableStateFlow<String?>(null)
    val skipIntroText = _skipIntroText.asStateFlow()

    private val _controlsShown = MutableStateFlow(true)
    val controlsShown = _controlsShown.asStateFlow()
    private val _seekBarShown = MutableStateFlow(true)
    val seekBarShown = _seekBarShown.asStateFlow()
    private val _areControlsLocked = MutableStateFlow(false)
    val areControlsLocked = _areControlsLocked.asStateFlow()

    val playerUpdate = MutableStateFlow<PlayerUpdates>(PlayerUpdates.None)
    val isBrightnessSliderShown = MutableStateFlow(false)
    val isVolumeSliderShown = MutableStateFlow(false)
    val currentBrightness = MutableStateFlow(brightnessManager.getCurrentBrightness())

    val sheetShown = MutableStateFlow(Sheets.None)
    val panelShown = MutableStateFlow(Panels.None)
    val dialogShown = MutableStateFlow<Dialogs>(Dialogs.None)
    private val _dismissSheet = MutableStateFlow(false)
    val dismissSheet = _dismissSheet.asStateFlow()

    // Pair(startingPosition, seekAmount)
    val gestureSeekAmount = MutableStateFlow<Pair<Int, Int>?>(null)

    private val _seekText = MutableStateFlow<String?>(null)
    val seekText = _seekText.asStateFlow()
    private val _doubleTapSeekAmount = MutableStateFlow(0)
    val doubleTapSeekAmount = _doubleTapSeekAmount.asStateFlow()
    private val _isSeekingForwards = MutableStateFlow(false)
    val isSeekingForwards = _isSeekingForwards.asStateFlow()

    private var timerJob: Job? = null
    private val _remainingTime = MutableStateFlow(0)
    val remainingTime = _remainingTime.asStateFlow()

    private val _fontList = MutableStateFlow<ImmutableList<String>>(persistentListOf())
    val fontList = _fontList.asStateFlow()

    // ANK -->
    private val unfilteredEpisodeList by lazy {
        val anime = anime!!
        runBlocking {
            // KMK -->
            if (anime.source == MERGED_SOURCE_ID) {
                getMergedChaptersByMangaId.await(anime.id, dedupe = false, applyFilter = false)
            } else {
                getEpisodesByAnimeId.await(anime.id, applyFilter = false)
            }
            // KMK <--
        }
    }
    // ANK <--

    init {
        viewModelScope.launchIO {
            subtitlePreferences.subtitleSystemFonts.changes().collectLatest {
                _fontList.update { _ -> fetchFonts(it).toPersistentList() }
            }
        }

        mpv.propFlow<Long>("time-pos")
            .filterNotNull()
            .onEach(::onSecondReached)
            .launchIn(viewModelScope)

        mpv.propFlow<Int>("chapter")
            .onEach(::onChapterChanged)
            .launchIn(viewModelScope)

        mpv.propFlow<MPVNode>("sid")
            .onEach { onSubtitleTrackSelectChange() }
            .launchIn(viewModelScope)

        mpv.propFlow<MPVNode>("secondary-sid")
            .onEach { onSubtitleTrackSelectChange() }
            .launchIn(viewModelScope)

        mpv.propFlow<MPVNode>("aid")
            .onEach { onAudioTrackSelectChange() }
            .launchIn(viewModelScope)

        mpv.propFlow<Long>("user-data/current-anime/intro-length")
            .filterNotNull()
            .onEach(::setAnimeSkipIntroLength)
            .launchIn(viewModelScope)

        mpv.propFlow<MPVNode>("track-list")
            .filterNotNull()
            .onEach { onTrackListChanged(it) }
            .launchIn(viewModelScope)

        // ANK -->
        // Loaded here rather than from initPlayer(): the buttons are independent of the episode
        // being opened, so they must survive a needsInit() short-circuit, and a database failure
        // must cost only the buttons instead of failing playback.
        viewModelScope.launchIO {
            try {
                setCustomButtons(getCustomButtons.getAll())
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to load custom buttons" }
            }
        }
        // ANK <--
    }

    // KANSHO -->
    private val _sleepAtEnd = MutableStateFlow(false)
    val sleepAtEnd = _sleepAtEnd.asStateFlow()

    /** Stop (instead of starting the next episode) once the current one finishes. */
    fun sleepAtEndOfEpisode() {
        startTimer(0)
        _sleepAtEnd.value = true
    }

    /** True once, when the episode ended while "end of episode" was armed: the caller must not autoplay. */
    fun consumeSleepAtEnd(): Boolean {
        if (!_sleepAtEnd.value) return false
        _sleepAtEnd.value = false
        mpv.setPropertyBoolean("pause", true)
        viewModelScope.launch { eventChannel.send(Event.ShowToast(KSR.strings.sleep_timer_ended_end)) }
        return true
    }
    // <-- KANSHO

    /**
     * Starts a sleep timer/cancels the current timer if [seconds] is less than 1.
     */
    fun startTimer(seconds: Int) {
        timerJob?.cancel()
        // KANSHO -->
        _sleepAtEnd.value = false
        // <-- KANSHO
        _remainingTime.value = seconds
        if (seconds < 1) return
        timerJob = viewModelScope.launch {
            for (time in seconds downTo 0) {
                _remainingTime.value = time
                delay(1000)
            }
            mpv.setPropertyBoolean("pause", true)
            eventChannel.send(Event.ShowToast(AYMR.strings.toast_sleep_timer_ended))
        }
    }

    fun fetchFonts(includeSystemFonts: Boolean): List<String> {
        // ANK -->
        val fontFiles = mutableListOf(subtitlePreferences.subtitleFont().defaultValue())
        // ANK <--

        storageManager.getFontsDirectory()?.listFiles()?.filter { file ->
            file.name?.lowercase()?.matches(FONT_EXTENSION_REGEX) == true
        }?.mapNotNull {
            try {
                // ANK -->
                it.openInputStream().use { s -> TTFFile.open(s) }.families.values.first()
                // ANK <--
            } catch (_: Exception) {
                null
            }
        }?.let {
            fontFiles.addAll(it)
        }

        if (!includeSystemFonts) {
            return fontFiles.distinct()
        }

        val fontDirectories = listOf(
            "/system/fonts/",
            "/product/fonts/",
        )

        for (directory in fontDirectories) {
            val dir = File(directory)
            if (dir.exists() && dir.isDirectory) {
                val files = dir.listFiles()
                files?.filter { file ->
                    file.isFile && file.name.lowercase().matches(FONT_EXTENSION_REGEX)
                }?.forEach { file ->
                    try {
                        fontFiles.add(
                            // ANK -->
                            file.inputStream().use { s -> TTFFile.open(s) }.families.values.first(),
                            // ANK <--
                        )
                    } catch (_: Exception) { }
                }
            }
        }

        return fontFiles.distinct()
    }

    private fun setCustomButtons(buttons: List<CustomButton>) {
        _customButtons.update { _ -> buttons.toPersistentList() }
        buttons.firstOrNull { it.isFavorite }?.let {
            _primaryButton.update { _ -> it }
            if (primaryButtonTitle.value.isEmpty()) {
                setPrimaryCustomButtonTitle(it)
            }
        }
    }

    fun isEpisodeOnline(): Boolean? {
        val anime = anime ?: return null
        val episode = currentEpisode.value ?: return null
        val source = currentSource.value ?: return null
        return source is HttpSource &&
            !EpisodeLoader.isDownload(
                episode.toDomainEpisode()!!,
                anime,
            )
    }

    fun clearTracks() {
        hasLoadedTracks.update { _ -> false }
        // ANK -->
        clearLoadedTrackStates()
        // ANK <--
        _externalAudioTracks.update { _ -> emptyList() }
        _externalSubtitleTracks.update { _ -> emptyList() }
    }

    // ANK -->
    /**
     * `hasLoadedSubs`/`hasLoadedAudio` only ever move false -> true, so they have to be cleared
     * whenever a new file starts loading. Otherwise the next file inherits the previous one's
     * "tracks are ready" state and [checkFileLoaded] releases the pause before this file's
     * external subs/audio have been fetched.
     */
    private fun clearLoadedTrackStates() {
        hasLoadedSubs.update { _ -> false }
        hasLoadedAudio.update { _ -> false }
    }
    // ANK <--

    fun updateIsLoadingEpisode(value: Boolean) {
        // ANK -->
        // Clear first, so `isLoadingEpisode` is never true while the flags still describe the
        // outgoing file -- `loadVideo()` resolves the video over the network before it gets to
        // `clearTracks()`, which would leave that window wide open.
        if (value) clearLoadedTrackStates()
        // ANK <--
        _isLoadingEpisode.update { _ -> value }
    }

    private fun updateEpisodeList(episodeList: List<Episode>) {
        _currentPlaylist.update { _ ->
            // ANK -->
            episodeList.toPersistentList()
            // ANK <--
        }
    }

    /**
     * When all subtitle/audio tracks are loaded, select the preferred one based on preferences,
     * or select the first one in the list if trackSelect fails.
     */
    fun onTrackListChanged(tracks: MPVNode) {
        val tracks = tracks.toObject<List<TrackNode>>(json).ifEmpty { return }
        if (hasLoadedTracks.value) {
            onTrackAdded(tracks)
        } else {
            hasLoadedTracks.update { _ -> true }
            onTracksLoaded(tracks)
        }
    }

    private fun onTrackAdded(tracks: List<TrackNode>) {
        val externalSubtitle = tracks.filter {
            it.isSubtitle && it.title?.startsWith(VideoTrack.TRACK_TITLE_TAG) == true
        }
        val externalAudio = tracks.filter {
            it.isAudio && it.title?.startsWith(VideoTrack.TRACK_TITLE_TAG) == true
        }

        externalSubtitle.forEach { track ->
            val idx = track.title!!.split("=")[1].toInt()
            val external = externalSubtitleTracks.value
                // ANK -->
                .getOrNull(idx) ?: return@forEach
            // ANK <--

            if (external.id != null) {
                // External subtitle has already been added
                return@forEach
            }

            updateSubtitleTrackAt(idx) {
                it.copy(id = track.id, state = TrackState.Loaded)
            }
            hasLoadedSubs.update { _ -> true }
            checkFileLoaded()
            selectSubById(track.id)
        }

        externalAudio.forEach { track ->
            val idx = track.title!!.split("=")[1].toInt()
            val external = externalAudioTracks.value
                // ANK -->
                .getOrNull(idx) ?: return@forEach
            // ANK <--

            if (external.id != null) {
                // External audio has already been added
                return@forEach
            }

            updateAudioTrackAt(idx) {
                it.copy(id = track.id, state = TrackState.Loaded)
            }
            hasLoadedAudio.update { _ -> true }
            checkFileLoaded()
            selectAudioById(track.id)
        }
    }

    /**
     * Called when embedded tracks are first loaded
     */
    private fun onTracksLoaded(tracks: List<TrackNode>) {
        // ANK -->
        // Drop whatever selection mpv carried over from the previous file before choosing this
        // file's tracks, instead of calling `selectAudio`/`selectSub` with a `force` flag:
        // selectSubById()/selectAudioById() toggle a track off when it is already the selected
        // one, so a carried-over id would turn the track below off instead of on -- as would the
        // onTrackAdded() selections that follow each `sub-add`/`audio-add` for this file.
        //
        // This has to happen here, on the file whose tracks are being selected, and not before
        // the `loadfile`: these properties change the `selected` field of the *outgoing* file's
        // track list, so mpv emits a `track-list` event for it that races the `loadfile`. Losing
        // that race routes the outgoing file's tracks into this function while hasLoadedTracks is
        // still false, and the new file's own list then arrives at onTrackAdded() and never gets
        // a preferred-track selection at all.
        mpv.setPropertyBoolean("sid", false)
        mpv.setPropertyBoolean("secondary-sid", false)
        mpv.setPropertyBoolean("aid", false)
        // ANK <--
        if (subtitleJobFor != playingKey()) subtitleJob?.cancel() // KANSHO: it was for the previous video
        val embeddedSubs = tracks.filter { it.isSubtitle }
        val embeddedAudio = tracks.filter { it.isAudio }
        val externalSubs = currentVideo.value?.subtitleTracks.orEmpty().distinctBy { it.url }
            // KANSHO -->
            .plus(addedSubtitles())
            .distinctBy { it.url }
            // <-- KANSHO
            .mapIndexed { idx, track -> VideoTrack.External(track, idx) }
        val externalAudio = currentVideo.value?.audioTracks.orEmpty().distinctBy { it.url }
            .mapIndexed { idx, track -> VideoTrack.External(track, idx) }

        _externalSubtitleTracks.update { _ -> externalSubs }
        _externalAudioTracks.update { _ -> externalAudio }

        // KANSHO -->
        val seriesLang = currentAnime.value?.id?.let { id ->
            runBlocking { runCatching { getSeriesLanguage.await(id) }.getOrNull() }
        }
        val memory = currentAnime.value?.id?.let { playerMemory.get(it) }
            ?: pageMemory.takeIf { pageMemoryFor == playingKey() }
            ?: PlayerMemory(subOff = _standalone.value?.resumeKey?.let(standalonePositions::subtitlesOff) == true)
        memory.speed?.let { mpv.setPropertyFloat("speed", it) }
        // <-- KANSHO
        // Another quality of the same video keeps the subtitle the user picked.
        val pickedSubtitle = externalSubs.firstOrNull { it.data.url == pickedSubtitleUrl && subtitlesFor == playingKey() }
        val preferredSubtitle = if (pickedSubtitle != null) {
            pickedSubtitle
        } else if (memory.subOff) {
            null
        } else {
            trackSelect.getPreferredTrackIndex(
                tracks = embeddedSubs.map { VideoTrack.Internal(it) } + externalSubs,
                subtitle = true,
                // KANSHO -->
                seriesLang = memory.sub ?: seriesLang?.sub,
                // <-- KANSHO
            )
        }
        if (preferredSubtitle == null) {
            hasLoadedSubs.update { _ -> true }
            // KANSHO -->
            if (!memory.subOff) {
                findSubtitles(
                    listOfNotNull(memory.sub ?: seriesLang?.sub),
                    hasTracks = embeddedSubs.isNotEmpty() || externalSubs.isNotEmpty(),
                    audioLanguages = embeddedAudio.mapNotNull { it.lang } + externalAudio.map { it.lang },
                )
            }
            // <-- KANSHO
        } else {
            selectSub(preferredSubtitle)
        }

        val preferredAudio = trackSelect.getPreferredTrackIndex(
            tracks = embeddedAudio.map { VideoTrack.Internal(it) } + externalAudio,
            subtitle = false,
            // KANSHO -->
            seriesLang = memory.audio ?: seriesLang?.audio,
            // <-- KANSHO
        )
        if (preferredAudio == null) {
            hasLoadedAudio.update { _ -> true }
        } else {
            selectAudio(preferredAudio)
        }

        // ANK -->
        // Nothing is waiting on an external track when neither branch above started a load, and
        // `track-list` can arrive after `file-loaded`, so this is the last chance to release the
        // episode-loading state. No-op while an external sub/audio load is still pending.
        checkFileLoaded()
        // ANK <--
    }

    fun addAudio(uri: Uri) {
        val url = uri.toString()
        val isContentUri = url.startsWith("content://")
        val path = (if (isContentUri) uri.openContentFd(context.applicationContext) else url)
            ?: return
        val name = if (isContentUri) uri.getFileName(context.applicationContext) else null
        if (name == null) {
            mpv.command("audio-add", path, "cached")
        } else {
            mpv.command("audio-add", path, "cached", name)
        }
    }

    fun addSubtitle(uri: Uri) {
        updateMemory { it.copy(subOff = false) } // KANSHO
        val url = uri.toString()
        val isContentUri = url.startsWith("content://")
        val path = (if (isContentUri) uri.openContentFd(context.applicationContext) else url)
            ?: return
        val name = if (isContentUri) uri.getFileName(context.applicationContext) else null
        addedFiles[path] = uri // KANSHO
        if (name == null) {
            mpv.command("sub-add", path, "cached")
        } else {
            mpv.command("sub-add", path, "cached", name)
        }
    }

    // KANSHO -->
    val onlineSubtitles by lazy { OnlineSubtitles(Injekt.get<NetworkHelper>().nonCloudflareClient, context.cacheDir) }

    private var subtitlesFor: Any? = null
    private var addedTracks = emptyList<Track>()
    private var pickedSubtitleUrl: String? = null

    /** The video being played, whichever of its streams is used. */
    private fun playingKey(): Any? = _standalone.value ?: currentEpisode.value?.id

    /** Subtitle choice for a browser video, kept while it plays so another quality doesn't undo it. */
    private var pageMemory = PlayerMemory()
    private var pageMemoryFor: Any? = null

    private fun updateMemory(change: (PlayerMemory) -> PlayerMemory) {
        val animeId = currentAnime.value?.id
        if (animeId != null) return playerMemory.update(animeId, change)
        val key = playingKey()
        pageMemory = change(if (pageMemoryFor == key) pageMemory else PlayerMemory())
        pageMemoryFor = key
        _standalone.value?.resumeKey?.let { standalonePositions.setSubtitlesOff(it, pageMemory.subOff) }
    }

    private fun addedSubtitles() = addedTracks.takeIf { subtitlesFor == playingKey() }.orEmpty()

    private fun rememberPicked(url: String?) {
        val key = playingKey()
        if (subtitlesFor != key) addedTracks = emptyList()
        subtitlesFor = key
        pickedSubtitleUrl = url
    }

    /** The show and episode being played, as far as they can be told, to look subtitles up. */
    fun subtitleQuery(): SubtitleQuery {
        _standalone.value?.let { return SubtitleQuery.guess(it.pageTitle, it.pageUrl, it.title) }
        val show = currentAnime.value?.title.orEmpty()
        val episode = currentEpisode.value ?: return SubtitleQuery(show)
        val named = SubtitleQuery.guess(episode.name, episode.url)
        val inShow = SubtitleQuery.guess(show)
        // Added sites fold the season into the number.
        val number = episode.episode_number
        val titleSeason = TitleMatch.explicitSeason(show)
        val season = if (number >= 10_000f) (number / 10_000f).toInt() else named.season?.takeIf { it > 1 } ?: titleSeason?.first
        val inSeason = (if (number >= 10_000f) number % 10_000f else number).toInt().takeIf { it > 0 }
        val movie = currentPlaylist.value.size == 1 && named.episode == null
        return SubtitleQuery(
            (titleSeason?.second ?: show).replace(Regex("\\s*\\((19|20)\\d{2}\\)\\s*$"), "").trim(' ', '-', ':'),
            inShow.year,
            if (movie) null else season ?: 1,
            if (movie) null else named.episode ?: inSeason,
        )
    }

    /** The job that looks for subtitles or lines them up with the sound; only one video is played at a time. */
    private var subtitleJob: Job? = null
    private var subtitleJobFor: Any? = null
    private var searchedFor: Any? = null

    /** Subtitle files with corrected timing, by the address of the original. */
    private val timedFiles = java.util.concurrent.ConcurrentHashMap<String, File>()

    /** Finds subtitles online when the video has none in a wanted language, unless that is turned off or browsing is private. */
    private fun findSubtitles(languages: List<String>, hasTracks: Boolean, audioLanguages: List<String>) {
        val key = playingKey() ?: return
        val private = incognitoMode || _standalone.value?.let { it.resumeKey == null } == true
        if (private || searchedFor == key || !subtitlePreferences.findSubtitles().get()) return
        searchedFor = key
        val wanted = languages + subtitlePreferences.preferredSubLanguages().get().parseCommaSeparatedList().ifEmpty { listOf("eng") }
        subtitleJob?.cancel()
        subtitleJobFor = key
        subtitleJob = viewModelScope.launchIO {
            try {
                if (subtitlesBurnedIn(hasTracks, languages.isNotEmpty(), audioLanguages)) {
                    logcat(LogPriority.INFO) { "Subtitles not looked up: this anime likely has them in the picture" }
                    return@launchIO
                }
                isLoadingEpisode.first { !it }
                delay(2000) // the video goes first
                // A title that isn't the very show (and season) looked for would bring up the wrong one.
                val result = onlineSubtitles.find(subtitleQuery().copy(alternatives = alternativeTitles()), lenient = true)?.takeIf { it.exact }
                val found = result?.subtitles.orEmpty()
                val language = wanted.firstOrNull { want -> found.any { OnlineSubtitle.isLanguage(it.lang, want) } } ?: return@launchIO
                val files = coroutineScope {
                    found.filter { OnlineSubtitle.isLanguage(it.lang, language) }.take(5).map { s ->
                        async { runCatching { s to onlineSubtitles.download(s.url) }.getOrNull() }
                    }.awaitAll()
                }.filterNotNull()
                if (files.isEmpty()) return@launchIO
                val matcher = subtitleMatcher()
                coroutineScope {
                    val fitting = async { matcher?.best(files.map { it.second }, pos?.toDouble() ?: 0.0) }
                    // Slow sound must not keep the subtitles away: they are corrected afterwards then.
                    // Subtitles that are only probably the right ones are used only when the sound confirms them.
                    val unconfirmed = result?.unconfirmed == true
                    val best = if (unconfirmed) fitting.await() else kotlinx.coroutines.withTimeoutOrNull(20_000L) { fitting.await() }
                    if (unconfirmed && best == null) return@coroutineScope
                    // The user may have picked something, or moved on, in the meantime.
                    if (playingKey() != key || subtitlesFor == key || mpv.getPropertyInt("sid") != null) {
                        fitting.cancel()
                        return@coroutineScope
                    }
                    var (subtitle, file) = files.firstOrNull { it.second == best?.first } ?: files.first()
                    if (best != null) timedFiles[subtitle.url] = SubtitleMatcher.corrected(file, listOf(best.second))
                    showOnlineSubtitle(subtitle)
                    eventChannel.send(Event.ShowToast(if (best != null) KSR.strings.subtitles_found_timed else KSR.strings.subtitles_found))
                    val late = best ?: fitting.await() ?: return@coroutineScope
                    if (best == null) {
                        if (playingKey() != key) return@coroutineScope
                        val better = files.first { it.second == late.first }
                        val corrected = SubtitleMatcher.corrected(better.second, listOf(late.second))
                        if (better.first == subtitle) {
                            showTimed(subtitle.url, corrected)
                        } else {
                            timedFiles[better.first.url] = corrected
                            showOnlineSubtitle(better.first)
                        }
                        subtitle = better.first
                        file = better.second
                        eventChannel.send(Event.ShowToast(KSR.strings.subtitles_timed))
                    }
                    refine(matcher!!, subtitle.url, file, late.second)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "No subtitles could be found online" }
            }
        }
    }

    private suspend fun subtitlesBurnedIn(hasTracks: Boolean, askedBefore: Boolean, audioLanguages: List<String>): Boolean {
        val anime = currentAnime.value
        val page = _standalone.value
        val source = currentSource.value
        return BurnedInSubtitles.likely(
            hasSubtitleTracks = hasTracks,
            askedBefore = askedBefore,
            categories = anime?.let { a -> runCatching { getCategories.await(a.id).map { it.name } }.getOrNull() }.orEmpty(),
            genres = anime?.genre.orEmpty(),
            audioLanguages = audioLanguages,
            fromExtension = page == null && source is HttpSource && source !is dev.lilrajoo.kansho.websource.WebSource,
            page = page?.let { "${it.pageTitle} ${it.pageUrl}" }.orEmpty(),
        )
    }

    /** Other names of the show the app already has, from its trackers and its own entry. Only read, nothing is fetched. */
    private suspend fun alternativeTitles(): List<String> {
        val anime = currentAnime.value ?: return emptyList()
        val tracked = runCatching { getTracks.await(anime.id).map { it.title } }.getOrDefault(emptyList())
        return (listOf(anime.title) + tracked).filter { it.isNotBlank() }.distinct().take(4)
    }

    /** Null when the sound can't be read cheaply enough. */
    private suspend fun subtitleMatcher(): SubtitleMatcher? {
        val length = duration?.toDouble()?.takeIf { it > 60 } ?: return null
        val video = currentVideo.value ?: return null
        val headers = video.headers ?: (currentSource.value as? HttpSource)?.headers
        val sampler = SoundSampler(context.applicationContext, Injekt.get<NetworkHelper>().client)
        val source = sampler.source(video.videoUrl, headers, mpv.getPropertyDouble("file-size")?.toLong()?.takeIf { it > 0 }, length) ?: return null
        return SubtitleMatcher(length) { sampler.loudness(source, it) }
    }

    /** Checks the rest of the video as well, and shows the subtitle anew if that changed its timing. */
    private suspend fun refine(matcher: SubtitleMatcher, url: String, file: File, first: SubtitleSync.Fit) {
        if (context.connectivityManager.isActiveNetworkMetered) return
        val fits = matcher.rest(file, first)
        if (fits.size > 1 && fits.any { kotlin.math.abs(it.shift - first.shift) > 0.2 }) {
            showTimed(url, SubtitleMatcher.corrected(file, fits))
        }
    }

    /** Swaps a subtitle for its corrected file, if it is still the one on screen. */
    private fun showTimed(url: String, file: File) {
        timedFiles[url] = file
        val track = externalSubtitleTracks.value.firstOrNull { it.data.url == url } ?: return
        if (track.id == null || mpv.getPropertyInt("sid") != track.id || mpv.getPropertyInt("secondary-sid") != null) return
        mpv.command("sub-remove", track.id.toString())
        val again = track.copy(id = null, mainSelection = -1, state = TrackState.Idle)
        updateSubtitleTrackAt(track.index) { again }
        selectSub(again)
    }

    /** Shows a subtitle the user picked at once, and corrects its timing as soon as that is known. */
    fun addOnlineSubtitle(subtitle: OnlineSubtitle) {
        updateMemory { it.copy(subOff = false) }
        showOnlineSubtitle(subtitle)
        subtitleJob?.cancel()
        if (timedFiles.containsKey(subtitle.url)) return
        val key = playingKey()
        subtitleJobFor = key
        subtitleJob = viewModelScope.launchIO {
            try {
                val file = onlineSubtitles.download(subtitle.url)
                val matcher = subtitleMatcher() ?: return@launchIO
                val (_, fit) = matcher.best(listOf(file), pos?.toDouble() ?: 0.0) ?: return@launchIO
                if (playingKey() != key) return@launchIO
                if (fit.ratio != 1.0 || kotlin.math.abs(fit.shift) > 0.2) {
                    showTimed(subtitle.url, SubtitleMatcher.corrected(file, listOf(fit)))
                    eventChannel.send(Event.ShowToast(KSR.strings.subtitles_timed))
                }
                refine(matcher, subtitle.url, file, fit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Subtitle timing could not be checked" }
            }
        }
    }

    /** Subtitle files the user added, by the address given to the player, to read them again. */
    private val addedFiles = java.util.concurrent.ConcurrentHashMap<String, Uri>()

    /** Only a subtitle that is a file of its own can be matched; those inside the video can't be read apart from it. */
    fun canMatchTiming(track: VideoTrack): Boolean = when (track) {
        is VideoTrack.External -> track.mainSelection != -1
        is VideoTrack.Internal -> track.data.mainSelection != null && LocalSubtitles.readable(track.data.external, track.data.externalFilename, addedFiles.keys)
    }

    /** Lines the chosen subtitle up with the sound of the video, when the user asks for it. Leaves it alone when that isn't clear. */
    fun matchTiming(track: VideoTrack) {
        if (!canMatchTiming(track)) return
        val key = playingKey()
        subtitleJob?.cancel()
        subtitleJobFor = key
        subtitleJob = viewModelScope.launchIO {
            try {
                eventChannel.send(Event.ShowToast(KSR.strings.subtitles_timing_checking))
                val file = when (track) {
                    is VideoTrack.External -> onlineSubtitles.download(track.data.url, _standalone.value?.subtitleHeaders?.get(track.data.url).orEmpty())
                    is VideoTrack.Internal -> localCopy(track.data.externalFilename.orEmpty())
                }
                val matcher = subtitleMatcher()
                if (matcher == null) {
                    eventChannel.send(Event.ShowToast(KSR.strings.subtitles_timing_no_sound))
                    return@launchIO
                }
                val fit = matcher.best(listOf(file), pos?.toDouble() ?: 0.0)?.second
                if (playingKey() != key) return@launchIO
                if (fit == null) {
                    eventChannel.send(Event.ShowToast(KSR.strings.subtitles_timing_unclear))
                    return@launchIO
                }
                val fits = if (LocalSubtitles.changes(fit)) listOf(fit) + matcher.rest(file, fit).drop(1) else emptyList()
                if (fits.isEmpty() || fits.none { LocalSubtitles.changes(it) }) {
                    eventChannel.send(Event.ShowToast(KSR.strings.subtitles_timing_ok))
                    return@launchIO
                }
                val corrected = SubtitleMatcher.corrected(file, fits)
                when (track) {
                    is VideoTrack.External -> showTimed(track.data.url, corrected)
                    is VideoTrack.Internal -> {
                        val wasMain = track.data.mainSelection != null
                        mpv.command("sub-remove", track.data.id.toString())
                        if (wasMain) mpv.command("sub-add", corrected.absolutePath, "select", track.data.title ?: corrected.name)
                    }
                }
                eventChannel.send(Event.ShowToast(KSR.strings.subtitles_timed))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Subtitle timing could not be matched" }
                eventChannel.send(Event.ShowToast(KSR.strings.subtitles_timing_unclear))
            }
        }
    }

    /** A copy in the cache of a subtitle file the user added, so the original is never written to. */
    private suspend fun localCopy(address: String): File = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val dir = File(context.cacheDir, "subtitles").apply { mkdirs() }
        val source = addedFiles[address]
        val extension = File(address).extension.takeIf { it.length in 2..4 } ?: "srt"
        val target = File(dir, "local-${eu.kanade.tachiyomi.util.lang.Hash.md5(address)}.$extension")
        val input = if (source != null) context.contentResolver.openInputStream(source) else File(address).inputStream()
        (input ?: throw java.io.IOException("Subtitle can't be read")).use { i -> target.outputStream().use { i.copyTo(it) } }
        target
    }

    /** Loads a subtitle found online and shows it instead of the current one. */
    private fun showOnlineSubtitle(subtitle: OnlineSubtitle) {
        val track = Track(subtitle.url, listOf(subtitle.language, subtitle.name).filter { it.isNotBlank() }.joinToString(" · "))
        rememberPicked(track.url)
        val shown = externalSubtitleTracks.value
        val existing = shown.firstOrNull { it.data.url == track.url }
        if (existing != null && existing.mainSelection != -1) return
        mpv.setPropertyBoolean("secondary-sid", false)
        mpv.setPropertyBoolean("sid", false)
        if (existing == null) {
            addedTracks = addedTracks + track
            val new = VideoTrack.External(track, shown.size)
            _externalSubtitleTracks.update { it + new }
            selectSub(new)
        } else {
            selectSub(existing)
        }
    }

    /** Subtitles saved to a file before the player opens them, by address; see [OnlineSubtitles.download]. */
    private val subtitleFiles = java.util.concurrent.ConcurrentHashMap<String, String>()

    private suspend fun openableSubtitle(url: String): String? {
        timedFiles[url]?.takeIf { it.exists() }?.let { return it.absolutePath.also { path -> subtitleFiles[url] = path } }
        val headers = _standalone.value?.subtitleHeaders?.get(url)
        if (headers == null && addedSubtitles().none { it.url == url }) return url
        return try {
            onlineSubtitles.download(url, headers.orEmpty()).absolutePath.also { subtitleFiles[url] = it }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Subtitle could not be downloaded" }
            onTrackLoadedFailure(url)
            if (!isLoadingEpisode.value) eventChannel.trySend(Event.ShowToast(KSR.strings.subtitles_load_failed))
            null
        }
    }

    /** A subtitle pick made by the user from the track sheet: also remembered for this series. */
    fun userSelectSub(track: VideoTrack) {
        subtitleJob?.cancel() // the user chose, so nothing may be swapped in any more
        rememberPicked((track as? VideoTrack.External)?.takeIf { it.mainSelection == -1 }?.data?.url)
        selectSub(track)
        val loaded = track is VideoTrack.Internal || (track is VideoTrack.External && track.id != null)
        if (loaded) {
            val off = mpv.getPropertyInt("sid") == null
            updateMemory { it.copy(subOff = off) }
            if (off) return
        } else {
            updateMemory { it.copy(subOff = false) }
        }
        val lang = rememberableLanguage(track.lang) ?: return
        updateMemory { it.copy(sub = lang) }
        val animeId = currentAnime.value?.id ?: return
        viewModelScope.launchIO { setSeriesLanguage.sub(animeId, lang) }
    }

    /** An audio pick made by the user from the track sheet: also remembered for this series. */
    fun userSelectAudio(track: VideoTrack) {
        selectAudio(track)
        val animeId = currentAnime.value?.id ?: return
        val lang = rememberableLanguage(track.lang) ?: return
        playerMemory.update(animeId) { it.copy(audio = lang) }
        viewModelScope.launchIO { setSeriesLanguage.audio(animeId, lang) }
    }

    /** Remember this speed for the show (null forgets it). */
    fun rememberSpeed(speed: Float?) {
        val animeId = currentAnime.value?.id ?: return
        playerMemory.update(animeId) { it.copy(speed = speed) }
    }
    // <-- KANSHO

    fun selectSub(track: VideoTrack) {
        when (track) {
            is VideoTrack.External -> {
                if (track.id == null) {
                    updateSubtitleTrackAt(track.index) {
                        it.copy(state = TrackState.Loading)
                    }
                    viewModelScope.launchIO {
                        // KANSHO -->
                        val path = openableSubtitle(track.data.url) ?: return@launchIO
                        // The list may have moved on to another video while it downloaded.
                        if (externalSubtitleTracks.value.getOrNull(track.index)?.data?.url != track.data.url) return@launchIO
                        // <-- KANSHO
                        mpv.command(
                            "sub-add",
                            path, // KANSHO
                            "auto",
                            "${VideoTrack.TRACK_TITLE_TAG}=${track.index}",
                        )
                    }
                } else {
                    hasLoadedSubs.update { _ -> true }
                    checkFileLoaded()
                    selectSubById(track.id)
                }
            }
            is VideoTrack.Internal -> {
                hasLoadedSubs.update { _ -> true }
                checkFileLoaded()
                selectSubById(track.data.id)
            }
        }
    }

    fun selectAudio(track: VideoTrack) {
        when (track) {
            is VideoTrack.External -> {
                if (track.id == null) {
                    updateAudioTrackAt(track.index) {
                        it.copy(state = TrackState.Loading)
                    }
                    viewModelScope.launchIO {
                        mpv.command(
                            "audio-add",
                            track.data.url,
                            "auto",
                            "${VideoTrack.TRACK_TITLE_TAG}=${track.index}",
                        )
                    }
                } else {
                    hasLoadedAudio.update { _ -> true }
                    checkFileLoaded()
                    selectAudioById(track.id)
                }
            }
            is VideoTrack.Internal -> {
                hasLoadedAudio.update { _ -> true }
                checkFileLoaded()
                selectAudioById(track.data.id)
            }
        }
    }

    private fun onAudioTrackSelectChange() {
        val id = mpv.getPropertyInt("aid")

        _externalAudioTracks.update { audioTracks ->
            audioTracks.map {
                it.copy(mainSelection = if (it.id != null && it.id == id) 0 else -1)
            }
        }
    }

    fun onTrackLoadedFailure(url: String) {
        val subtitleIdx = externalSubtitleTracks.value.indexOfFirst {
            it.data.url == url || subtitleFiles[it.data.url] == url // KANSHO
        }
        if (subtitleIdx != -1) {
            updateSubtitleTrackAt(subtitleIdx) {
                it.copy(state = TrackState.Error)
            }
            hasLoadedSubs.update { _ -> true }
            checkFileLoaded()
        }
        val audioIdx = externalAudioTracks.value.indexOfFirst {
            it.data.url == url
        }
        if (audioIdx != -1) {
            updateAudioTrackAt(audioIdx) {
                it.copy(state = TrackState.Error)
            }
            hasLoadedAudio.update { _ -> true }
            checkFileLoaded()
        }
    }

    fun onSubtitleTrackSelectChange() {
        val id = mpv.getPropertyInt("sid")
        val sid = mpv.getPropertyInt("secondary-sid")

        _externalSubtitleTracks.update { subtitleTracks ->
            subtitleTracks.map {
                it.copy(
                    mainSelection = when (it.id) {
                        null -> -1
                        id -> 0
                        sid -> 1
                        else -> -1
                    },
                )
            }
        }
    }

    private fun selectSubById(id: Int) {
        val selectedSubs = Pair(mpv.getPropertyInt("sid"), mpv.getPropertyInt("secondary-sid"))
        when (id) {
            selectedSubs.first -> Pair(selectedSubs.second, null)
            selectedSubs.second -> Pair(selectedSubs.first, null)
            else -> if (selectedSubs.first != null) Pair(selectedSubs.first, id) else Pair(id, null)
        }.let {
            it.second?.let { mpv.setPropertyInt("secondary-sid", it) }
                ?: mpv.setPropertyBoolean("secondary-sid", false)
            it.first?.let { mpv.setPropertyInt("sid", it) } ?: mpv.setPropertyBoolean("sid", false)
        }
    }

    private fun selectAudioById(id: Int) {
        // ANK: `force` was removed since we reset audio ID in `onTracksLoaded()`
        if (id == mpv.getPropertyInt("aid")) {
            mpv.setPropertyBoolean("aid", false)
        } else {
            mpv.setPropertyInt("aid", id)
        }
    }

    private fun updateSubtitleTrackAt(index: Int, transform: (VideoTrack.External) -> VideoTrack.External) {
        _externalSubtitleTracks.update { externalSubtitles ->
            externalSubtitles.toMutableList().apply {
                this[index] = transform(this[index])
            }
        }
    }

    private fun updateAudioTrackAt(index: Int, transform: (VideoTrack.External) -> VideoTrack.External) {
        _externalAudioTracks.update { externalAudio ->
            externalAudio.toMutableList().apply {
                this[index] = transform(this[index])
            }
        }
    }

    fun getChapterCount(): Int {
        return mpv.getPropertyInt("chapter-list/count") ?: 0
    }

    fun addTimestamps(timestamps: List<TimeStamp>) {
        if (timestamps.isEmpty()) return
        // KANSHO -->
        stampedKinds = timestamps.mapNotNull {
            when (it.type) {
                ChapterType.Opening, ChapterType.MixedOp -> SkipKind.Intro
                ChapterType.Recap -> SkipKind.Recap
                ChapterType.Ending -> SkipKind.Outro
                ChapterType.Other -> null
            }
        }.toSet()
        stampedCredits = timestamps.lastOrNull { it.type == ChapterType.Ending }
            ?.let { SkipWindow(SkipKind.Outro, it.start.toInt(), it.end.toInt()) }
        // <-- KANSHO
        val current = (
            mpv.getPropertyNode("chapter-list")
                ?.toObject<List<ChapterNode>>(json) ?: emptyList()
            )
            .map {
                IndexedSegment(
                    name = it.chapterTitle,
                    start = it.time,
                    index = 0,
                    // ANK -->
                    chapterType = it.chapterType,
                    // ANK <--
                )
            }
        val merged = ChapterUtils.mergeChapters(current, timestamps, duration)

        val node = MPVNode.ArrayNode(
            merged.map { c ->
                MPVNode.MapNode(
                    value = mapOf(
                        "time" to MPVNode.DoubleNode(c.start.toDouble()),
                        "title" to MPVNode.StringNode(c.name),
                    ),
                )
            }.toTypedArray(),
        )
        // KANSHO -->
        chapterHandled = false
        // <-- KANSHO
        mpv.setPropertyNode("chapter-list", node)
        // KANSHO -->
        // An opening at 0:00 takes the place of the chapter that was already playing, so mpv reports no change.
        viewModelScope.launch {
            delay(500)
            if (!chapterHandled) onChapterChanged(mpv.getPropertyInt("chapter"))
        }
        // <-- KANSHO
    }

    private fun updatePausedState() {
        if (pausedState.value == null) {
            _pausedState.update { _ -> paused }
        }
    }

    /**
     * Check when file has loaded and see if the player can be (un)paused.
     *
     * If external subs/audio tracks was selected, wait until mpv has fetched them.
     */
    fun checkFileLoaded() {
        // ANK -->
        if (!hasLoadedSubs.value || !hasLoadedAudio.value) return
        // Track-load callbacks arrive on mpv's event thread, so a read-then-write on
        // isLoadingEpisode would let a subtitle and an audio event both pass the guard and
        // (un)pause twice. The CAS makes exactly one caller win.
        if (!_isLoadingEpisode.compareAndSet(expect = true, update = false)) return
        _pausedState.getAndUpdate { null }?.let {
            if (it) {
                pause()
            } else {
                unpause()
            }
        }
        // ANK <--
    }

    fun pauseUnpause() = mpv.command("cycle", "pause")
    fun pause() = mpv.setPropertyBoolean("pause", true)
    fun unpause() = mpv.setPropertyBoolean("pause", false)

    private val showStatusBar = playerPreferences.showSystemStatusBar().get()
    fun showControls() {
        if (sheetShown.value != Sheets.None ||
            panelShown.value != Panels.None ||
            dialogShown.value != Dialogs.None
        ) {
            return
        }
        if (showStatusBar) {
            viewModelScope.launch {
                eventChannel.send(Event.SetStatusBar(true))
            }
        }
        _controlsShown.update { true }
    }

    fun hideControls() {
        viewModelScope.launch {
            eventChannel.send(Event.SetStatusBar(false))
        }
        _controlsShown.update { false }
    }

    fun hideSeekBar() {
        _seekBarShown.update { false }
    }

    fun showSeekBar() {
        if (sheetShown.value != Sheets.None) return
        _seekBarShown.update { true }
    }

    fun lockControls() {
        _areControlsLocked.update { true }
    }

    fun unlockControls() {
        _areControlsLocked.update { false }
    }

    fun dismissSheet() {
        _dismissSheet.update { _ -> true }
    }

    private fun resetDismissSheet() {
        _dismissSheet.update { _ -> false }
    }

    fun showSheet(sheet: Sheets) {
        sheetShown.update { sheet }
        if (sheet == Sheets.None) {
            resetDismissSheet()
            showControls()
        } else {
            hideControls()
            panelShown.update { Panels.None }
            dialogShown.update { Dialogs.None }
        }
    }

    fun showPanel(panel: Panels) {
        panelShown.update { panel }
        if (panel == Panels.None) {
            showControls()
        } else {
            hideControls()
            sheetShown.update { Sheets.None }
            dialogShown.update { Dialogs.None }
        }
    }

    fun showDialog(dialog: Dialogs) {
        dialogShown.update { dialog }
        if (dialog == Dialogs.None) {
            showControls()
        } else {
            hideControls()
            sheetShown.update { Sheets.None }
            panelShown.update { Panels.None }
        }
    }

    fun seekBy(offset: Int, precise: Boolean = false) {
        mpv.command("seek", offset.toString(), if (precise) "relative+exact" else "relative")
    }

    fun seekTo(position: Int, precise: Boolean = true) {
        if (position !in 0..(mpv.getPropertyInt("duration") ?: 0)) return
        mpv.command("seek", position.toString(), if (precise) "absolute" else "absolute+keyframes")
    }

    fun changeBrightnessTo(
        brightness: Float,
    ) {
        currentBrightness.update { _ -> brightness.coerceIn(-0.75f, 1f) }
        viewModelScope.launch {
            eventChannel.send(Event.SetBrightness(brightness.coerceIn(0f, 1f)))
        }
    }

    fun displayBrightnessSlider() {
        isBrightnessSliderShown.update { true }
    }

    val maxVolume = audioManager.getMaxVolume()
    fun changeVolumeBy(change: Int) {
        val mpvVolume = mpv.getPropertyInt("volume")
        if ((volumeBoostCap ?: audioPreferences.volumeBoostCap().get()) > 0 && currentVolume.value == maxVolume) {
            if (mpvVolume == 100 && change < 0) changeVolumeTo(currentVolume.value + change)
            val finalMPVVolume = (mpvVolume?.plus(change))?.coerceAtLeast(100)
                // ANK -->
                ?: (currentVolume.value + change)
            // ANK <--
            if (finalMPVVolume in 100..(volumeBoostCap ?: audioPreferences.volumeBoostCap().get()) + 100) {
                changeMPVVolumeTo(finalMPVVolume)
                return
            }
        }
        changeVolumeTo(currentVolume.value + change)
    }

    fun changeVolumeTo(volume: Int) {
        val newVolume = volume.coerceIn(0..maxVolume)
        audioManager.setVolume(newVolume)
        currentVolume.update { newVolume }
    }

    fun changeMPVVolumeTo(volume: Int) {
        mpv.setPropertyInt("volume", volume)
    }

    fun displayVolumeSlider() {
        isVolumeSliderShown.update { true }
    }

    fun setAutoPlay(value: Boolean) {
        val textRes = if (value) {
            AYMR.strings.enable_auto_play
        } else {
            AYMR.strings.disable_auto_play
        }
        playerUpdate.update { PlayerUpdates.ShowTextResource(textRes) }
        playerPreferences.autoplayEnabled().set(value)
    }

    @Suppress("DEPRECATION")
    fun changeVideoAspect(aspect: VideoAspect) {
        viewModelScope.launch {
            eventChannel.send(Event.ChangeVideoAspect(aspect))
        }
    }

    fun setAspect(aspect: VideoAspect, pan: Double, ratio: Double) {
        mpv.setPropertyDouble("panscan", pan)
        mpv.setPropertyDouble("video-aspect-override", ratio)
        playerPreferences.aspectState().set(aspect)
        playerUpdate.update { PlayerUpdates.AspectRatio }
    }

    fun cycleScreenRotations() {
        viewModelScope.launch {
            eventChannel.send(Event.CycleRotations)
        }
    }

    fun handleLuaInvocation(property: String, value: String) {
        val data = value
            .removePrefix("\"")
            .removeSuffix("\"")
            .ifEmpty { return }

        when (property.substringAfterLast("/")) {
            "show_text" -> playerUpdate.update { PlayerUpdates.ShowText(data) }
            "toggle_ui" -> {
                when (data) {
                    "show" -> showControls()
                    "toggle" -> {
                        if (controlsShown.value) hideControls() else showControls()
                    }
                    "hide" -> {
                        sheetShown.update { Sheets.None }
                        panelShown.update { Panels.None }
                        dialogShown.update { Dialogs.None }
                        hideControls()
                    }
                }
            }
            "show_panel" -> {
                when (data) {
                    "subtitle_settings" -> showPanel(Panels.SubtitleSettings)
                    "subtitle_delay" -> showPanel(Panels.SubtitleDelay)
                    "audio_delay" -> showPanel(Panels.AudioDelay)
                    "video_filters" -> showPanel(Panels.VideoFilters)
                }
            }
            "set_button_title" -> {
                _primaryButtonTitle.update { _ -> data }
            }
            "reset_button_title" -> {
                _customButtons.value.firstOrNull { it.isFavorite }?.let {
                    setPrimaryCustomButtonTitle(it)
                }
            }
            "switch_episode" -> {
                when (data) {
                    "n" -> changeEpisode(false)
                    "p" -> changeEpisode(true)
                }
            }
            "launch_int_picker" -> {
                val (title, nameFormat, start, stop, step, pickerProperty) = data.split("|")
                val defaultValue = mpv.getPropertyInt(pickerProperty)
                    // ANK -->
                    ?: return
                // ANK <--
                showDialog(
                    Dialogs.IntegerPicker(
                        defaultValue = defaultValue,
                        minValue = start.toInt(),
                        maxValue = stop.toInt(),
                        step = step.toInt(),
                        nameFormat = nameFormat,
                        title = title,
                        onChange = { mpv.setPropertyInt(pickerProperty, it) },
                        onDismissRequest = { showDialog(Dialogs.None) },
                    ),
                )
            }
            "show_seek_text" -> {
                val (forward, text) = data.split("|", limit = 2)
                showSeekText(forward == "true", text)
            }
            "pause" -> {
                when (data) {
                    "pause" -> pause()
                    "unpause" -> unpause()
                    "pauseunpause" -> pauseUnpause()
                }
            }
            "seek_to_with_text" -> {
                val (seekValue, text) = data.split("|", limit = 2)
                seekToWithText(seekValue.toInt(), text)
            }
            "seek_by_with_text" -> {
                val (seekValue, text) = data.split("|", limit = 2)
                seekByWithText(seekValue.toInt(), text)
            }
            "seek_by" -> seekByWithText(data.toInt(), null)
            "seek_to" -> seekToWithText(data.toInt(), null)
            "toggle_button" -> {
                fun showButton() {
                    if (_primaryButton.value == null) {
                        _primaryButton.update {
                            customButtons.value.firstOrNull { it.isFavorite }
                        }
                    }
                }

                when (data) {
                    "show" -> showButton()
                    "hide" -> _primaryButton.update { null }
                    "toggle" -> if (_primaryButton.value == null) showButton() else _primaryButton.update { null }
                }
            }
            "software_keyboard" -> {
                viewModelScope.launch {
                    when (data) {
                        "show" -> eventChannel.send(Event.SetKeyboard(true))
                        "hide" -> eventChannel.send(Event.SetKeyboard(false))
                        "toggle" -> eventChannel.send(Event.ToggleKeyboard)
                    }
                }
            }
        }

        mpv.setPropertyString(property, "")
    }

    private operator fun <T> List<T>.component6(): T = get(5)

    private val doubleTapToSeekDuration = gesturePreferences.skipLengthPreference().get()
    private val preciseSeek = gesturePreferences.playerSmoothSeek().get()
    private val showSeekBar = gesturePreferences.showSeekBar().get()

    private fun showSeekText(isForward: Boolean, text: String) {
        _seekText.update { _ -> text }
        _isSeekingForwards.update { _ -> isForward }
        _doubleTapSeekAmount.update { _ -> if (isForward) 1 else -1 }
        if (showSeekBar) showSeekBar()
    }

    private fun seekToWithText(seekValue: Int, text: String?) {
        _isSeekingForwards.value = seekValue > 0
        _doubleTapSeekAmount.value = seekValue - (pos ?: return)
        _seekText.update { _ -> text }
        seekTo(seekValue, preciseSeek)
        if (showSeekBar) showSeekBar()
    }

    private fun seekByWithText(value: Int, text: String?) {
        _doubleTapSeekAmount.update {
            if ((value < 0 && it < 0) || (pos ?: return) + value > (duration ?: return)) 0 else it + value
        }
        _seekText.update { text }
        _isSeekingForwards.value = value > 0
        seekBy(value, preciseSeek)
        if (showSeekBar) showSeekBar()
    }

    fun updateSeekAmount(amount: Int) {
        _doubleTapSeekAmount.update { _ -> amount }
    }

    fun updateSeekText(value: String?) {
        _seekText.update { _ -> value }
    }

    fun leftSeek() {
        if ((pos ?: return) > 0) _doubleTapSeekAmount.value -= doubleTapToSeekDuration
        _isSeekingForwards.value = false
        seekBy(-doubleTapToSeekDuration, preciseSeek)
        if (showSeekBar) showSeekBar()
    }

    fun rightSeek() {
        if ((pos ?: return) < (duration ?: return)) {
            _doubleTapSeekAmount.value += doubleTapToSeekDuration
        }
        _isSeekingForwards.value = true
        seekBy(doubleTapToSeekDuration, preciseSeek)
        if (showSeekBar) showSeekBar()
    }

    fun resetHosterState() {
        _pausedState.update { _ -> false }
        _hosterState.update { _ -> emptyList() }
        _hosterList.update { _ -> emptyList() }
        _hosterExpandedList.update { _ -> emptyList() }
        _selectedHosterVideoIndex.update { _ -> Pair(-1, -1) }
    }

    fun changeEpisode(previous: Boolean, autoPlay: Boolean = false) {
        viewModelScope.launch {
            if (previous && !hasPreviousEpisode.value) {
                eventChannel.send(Event.ShowToast(AYMR.strings.no_prev_episode))
                return@launch
            }

            if (!previous && !hasNextEpisode.value) {
                eventChannel.send(Event.ShowToast(AYMR.strings.no_next_episode))
                return@launch
            }

            eventChannel.send(
                Event.ChangeEpisode(
                    episodeId = getAdjacentEpisodeId(previous = previous),
                    autoPlay = autoPlay,
                ),
            )
        }
    }

    fun handleLeftDoubleTap() {
        when (gesturePreferences.leftDoubleTapGesture().get()) {
            SingleActionGesture.Seek -> {
                leftSeek()
            }
            SingleActionGesture.PlayPause -> {
                pauseUnpause()
            }
            SingleActionGesture.Custom -> {
                mpv.command("keypress", CustomKeyCodes.DoubleTapLeft.keyCode)
            }
            SingleActionGesture.None -> {}
            SingleActionGesture.Switch -> changeEpisode(true)
        }
    }

    fun handleCenterDoubleTap() {
        when (gesturePreferences.centerDoubleTapGesture().get()) {
            SingleActionGesture.PlayPause -> {
                pauseUnpause()
            }
            SingleActionGesture.Custom -> {
                mpv.command("keypress", CustomKeyCodes.DoubleTapCenter.keyCode)
            }
            SingleActionGesture.Seek -> {}
            SingleActionGesture.None -> {}
            SingleActionGesture.Switch -> {}
        }
    }

    fun handleRightDoubleTap() {
        when (gesturePreferences.rightDoubleTapGesture().get()) {
            SingleActionGesture.Seek -> {
                rightSeek()
            }
            SingleActionGesture.PlayPause -> {
                pauseUnpause()
            }
            SingleActionGesture.Custom -> {
                mpv.command("keypress", CustomKeyCodes.DoubleTapRight.keyCode)
            }
            SingleActionGesture.None -> {}
            SingleActionGesture.Switch -> changeEpisode(false)
        }
    }

    override fun onCleared() {
        // KANSHO -->
        dev.lilrajoo.kansho.servers.ServerPreferences.active = null
        // <-- KANSHO
        if (currentEpisode.value != null) {
            saveWatchingProgress(currentEpisode.value!!)
            episodeToDownload?.let {
                downloadManager.addDownloadsToStartOfQueue(listOf(it))
            }
        }

        // ANK -->
        // `mpv` is owned by this (potentially retained) ViewModel, so it must only be
        // closed when the ViewModel itself is cleared, not on every activity destruction
        // (e.g. config changes), otherwise a recreated activity gets a dead MPV instance.
        mpv.close()
        // ANK <--
    }

    fun updateCastProgress(position: Float) {
        // ANK -->
        castPos = position.toInt()
        // ANK <--
    }

    fun resumeFromCast() {
        // ANK -->
        val lastPosition = castPos
        // ANK <--

        logcat { "Reanudando el video local desde: $lastPosition segundos" }

        if (lastPosition > 0) {
            seekTo(lastPosition) // Move the local player to the last position
        }
    }

    // ====== OLD ======

    private val eventChannel = Channel<Event>()
    val eventFlow = eventChannel.receiveAsFlow()

    // ANK -->
    /**
     * Whether the global or the anime's per-extension incognito mode is on. Set in [init] once the anime and its
     * source are known, so a merged entry can check its child sources.
     */
    var incognitoMode: Boolean = getIncognitoState.await(null)
        private set
    // ANK <--
    private val downloadAheadAmount = downloadPreferences.autoDownloadWhileReading().get()

    internal val relativeTime = uiPreferences.relativeTime().get()
    internal val dateFormat = uiPreferences.dateFormat().get()

    /**
     * The position in the current video. Used to restore from process kill.
     */
    private var episodePosition = savedState.get<Long>("episode_position")
        set(value) {
            savedState["episode_position"] = value
            field = value
        }

    /**
     * The current video's quality index. Used to restore from process kill.
     */
    private var qualityIndex = savedState.get<Pair<Int, Int>>("quality_index") ?: Pair(-1, -1)
        set(value) {
            savedState["quality_index"] = value
            field = value
        }

    /**
     * The episode id of the currently loaded episode. Used to restore from process kill.
     */
    private var episodeId = savedState.get<Long>("episode_id") ?: -1L
        set(value) {
            savedState["episode_id"] = value
            field = value
        }

    private var episodeToDownload: Download? = null

    private fun filterEpisodeList(
        // ANK -->
        anime: Anime,
        episodes: List<DomainEpisode>,
        animeMap: Map<Long, Anime>?,
        selectedEpisode: DomainEpisode,
    ): List<DomainEpisode> {
        fun isEpisodeDownloaded(episode: DomainEpisode): Boolean {
            val episodeAnime = animeMap?.get(episode.animeId) ?: anime
            return downloadManager.isEpisodeDownloaded(
                episodeName = episode.name,
                episodeScanlator = episode.scanlator,
                animeTitle = episodeAnime.ogTitle,
                sourceId = episodeAnime.source,
            )
        }

        val skipSeen = playerPreferences.skipSeen().get()
        val skipFiltered = playerPreferences.skipFiltered().get()

        return when {
            (skipSeen || skipFiltered) -> {
                // ANK <--
                val filteredEpisodes = episodes.filterNot {
                    // ANK -->
                    when {
                        skipSeen && it.seen -> true
                        skipFiltered -> {
                            // ANK <--
                            (anime.unseenFilterRaw == Anime.EPISODE_SHOW_SEEN && !it.seen) ||
                                (anime.unseenFilterRaw == Anime.EPISODE_SHOW_UNSEEN && it.seen) ||
                                // SY -->
                                (anime.downloadedFilterRaw == Anime.EPISODE_SHOW_DOWNLOADED && !isEpisodeDownloaded(it)) ||
                                (anime.downloadedFilterRaw == Anime.EPISODE_SHOW_NOT_DOWNLOADED && isEpisodeDownloaded(it)) ||
                                // SY <--
                                (anime.bookmarkedFilterRaw == Anime.EPISODE_SHOW_BOOKMARKED && !it.bookmark) ||
                                (anime.bookmarkedFilterRaw == Anime.EPISODE_SHOW_NOT_BOOKMARKED && it.bookmark) ||
                                (anime.fillermarkedFilterRaw == Anime.EPISODE_SHOW_FILLERMARKED && !it.fillermark) ||
                                (anime.fillermarkedFilterRaw == Anime.EPISODE_SHOW_NOT_FILLERMARKED && it.fillermark)
                            // ANK -->
                        }
                        else -> false
                    }
                }

                if (filteredEpisodes.any { it.id == selectedEpisode.id }) {
                    filteredEpisodes
                } else {
                    filteredEpisodes + listOf(selectedEpisode)
                }
            }
            else -> episodes
        }
        // ANK <--
    }

    fun getCurrentEpisodeIndex(): Int {
        return currentPlaylist.value.indexOfFirst { currentEpisode.value?.id == it.id }
    }

    private fun getAdjacentEpisodeId(previous: Boolean): Long {
        val newIndex = if (previous) getCurrentEpisodeIndex() - 1 else getCurrentEpisodeIndex() + 1

        return when {
            previous && getCurrentEpisodeIndex() == 0 -> -1L
            !previous && currentPlaylist.value.lastIndex == getCurrentEpisodeIndex() -> -1L
            else -> currentPlaylist.value.getOrNull(newIndex)?.id ?: -1L
        }
    }

    fun updateHasNextEpisode(value: Boolean) {
        _hasNextEpisode.update { _ -> value }
    }

    fun updateHasPreviousEpisode(value: Boolean) {
        _hasPreviousEpisode.update { _ -> value }
    }

    fun showEpisodeListDialog() {
        if (anime != null) {
            showDialog(Dialogs.EpisodeList)
        }
    }

    /**
     * Called when the activity is saved and not changing configurations. It updates the database
     * to persist the current progress of the active episode.
     */
    fun onSaveInstanceStateNonConfigurationChange() {
        val currentEpisode = currentEpisode.value ?: return
        // ANK -->
        val incognito = incognitoMode
        viewModelScope.launchNonCancellable {
            saveEpisodeProgress(currentEpisode, incognito)
        }
        // ANK <--
    }

    // ====== Initialize anime, episode, hoster, and video list ======

    fun updateIsLoadingHosters(value: Boolean) {
        _isLoadingHosters.update { _ -> value }
    }

    /**
     * Whether this viewModel is initialized with the correct episode.
     */
    private fun needsInit(animeId: Long, episodeId: Long): Boolean {
        return anime?.id != animeId || currentEpisode.value?.id != episodeId
    }

    data class InitResult(
        val hosterList: List<Hoster>?,
        val videoIndex: Pair<Int, Int>,
        val position: Long?,
    )

    private var currentHosterList: List<Hoster>? = null

    class ExceptionWithStringResource(
        message: String,
        val stringResource: StringResource,
    ) : Exception(message)

    suspend fun init(
        animeId: Long,
        initialEpisodeId: Long,
        hostList: String,
        hostIndex: Int,
        vidIndex: Int,
    ): Pair<InitResult, Result<Boolean>> {
        val defaultResult = InitResult(currentHosterList, qualityIndex, null)
        if (!needsInit(animeId, initialEpisodeId)) return Pair(defaultResult, Result.success(true))
        return try {
            val anime = getAnime.await(animeId)
            if (anime != null) {
                // SY -->
                sourceManager.isInitialized.first { it }
                val source = sourceManager.getOrStub(anime.source)
                val mergedReferences = if (source is MergedSource) {
                    getMergedReferencesById.await(anime.id)
                } else {
                    emptyList()
                }
                val mergedManga = if (source is MergedSource) {
                    getMergedMangaById.await(anime.id)
                        .associateBy { it.id }
                } else {
                    emptyMap()
                }
                // ANK -->
                // Before the anime is published, so the player never pairs it with another anime's flag
                discordNsfw = anime.id to source.isNsfw(anime.id)
                // ANK <--
                _currentAnime.update { _ -> anime }
                animeTitle.update { _ -> anime.title }
                sourceManager.isInitialized.first { it }
                episodeId = initialEpisodeId

                updateEpisodeList(initEpisodeList(anime))

                val episode = currentPlaylist.value.first { it.id == episodeId }

                _currentEpisode.update { _ -> episode }
                _currentSource.update { _ -> source }
                // ANK -->
                incognitoMode = getIncognitoState.await(source.id, anime.id)
                // ANK <--

                updateEpisode(episode)

                _hasPreviousEpisode.update { _ -> getCurrentEpisodeIndex() != 0 }
                _hasNextEpisode.update { _ -> getCurrentEpisodeIndex() != currentPlaylist.value.size - 1 }

                // Write to mpv table
                val parentTitle = anime.parentId?.let { getAnime.await(it)?.title } ?: ""
                mpv.setPropertyString("user-data/current-anime/anime-title", anime.title)
                mpv.setPropertyString("user-data/current-anime/parent-title", parentTitle)
                mpv.setPropertyInt("user-data/current-anime/intro-length", getAnimeSkipIntroLength())
                mpv.setPropertyString(
                    "user-data/current-anime/category",
                    getCategories.await(anime.id).joinToString {
                        it.name
                    },
                )

                val currentEp = currentEpisode.value
                    ?: throw ExceptionWithStringResource("No episode loaded", AYMR.strings.no_episode_loaded)
                if (hostList.isNotBlank()) {
                    currentHosterList = hostList.toHosterList().ifEmpty {
                        currentHosterList = null
                        throw ExceptionWithStringResource(
                            "Hoster selected from empty list",
                            AYMR.strings.select_hoster_from_empty_list,
                        )
                    }
                    qualityIndex = Pair(hostIndex, vidIndex)
                } else {
                    EpisodeLoader.getHosters(
                        episode = currentEp.toDomainEpisode()!!,
                        anime = anime,
                        source = source,
                        sourceManager = sourceManager,
                        mergedReferences = mergedReferences,
                        mergedManga = mergedManga,
                    )
                        .takeIf { it.isNotEmpty() }
                        ?.also { currentHosterList = it }
                        ?: run {
                            currentHosterList = null
                            throw ExceptionWithStringResource("Hoster list is empty", AYMR.strings.no_hosters)
                        }
                }

                val result = InitResult(
                    hosterList = currentHosterList,
                    videoIndex = qualityIndex,
                    position = episodePosition,
                )
                Pair(result, Result.success(true))
            } else {
                // Unlikely but okay
                Pair(defaultResult, Result.success(false))
            }
        } catch (e: Throwable) {
            Pair(defaultResult, Result.failure(e))
        }
    }

    private fun updateEpisode(episode: Episode) {
        mediaTitle.update { _ -> episode.name }
        _isEpisodeOnline.update { _ -> isEpisodeOnline() == true }
        mpv.setPropertyDouble("user-data/current-anime/episode-number", episode.episode_number.toDouble())
    }

    /**
     * Episode list for the active anime. It's retrieved lazily and should be accessed for the first
     * time in a background thread to avoid blocking the UI.
     */
    private fun initEpisodeList(anime: Anime): List<Episode> {
        // ANK -->
        val (episodes, animeMap) = runBlocking {
            if (anime.source == MERGED_SOURCE_ID) {
                getMergedChaptersByMangaId.await(anime.id, applyFilter = true) to
                    getMergedMangaById.await(anime.id)
                        .associateBy { it.id }
            } else {
                getEpisodesByAnimeId.await(anime.id, applyFilter = true) to null
            }
        }

        val selectedEpisode = episodes.find { it.id == episodeId }
            ?: error("Requested episode of id $episodeId not found in episode list")

        val episodesForPlayer = filterEpisodeList(anime, episodes, animeMap, selectedEpisode)
        // ANK <--

        return episodesForPlayer
            .sortedWith(getEpisodeSort(anime, sortDescending = false))
            // ANK -->
            .run {
                if (playerPreferences.skipDupe().get()) {
                    removeDuplicates(selectedEpisode)
                } else {
                    this
                }
            }
            // ANK <--
            .run {
                if (basePreferences.downloadedOnly().get()) {
                    filterDownloaded(anime, animeMap)
                } else {
                    this
                }
            }
            .map { it.toDbEpisode() }
    }

    private var getHosterVideoLinksJob: Job? = null

    fun cancelHosterVideoLinksJob() {
        getHosterVideoLinksJob?.cancel()
    }

    // ANK -->
    /**
     * Set when a video selection had to be postponed because every ready candidate was
     * exhausted while some hosters were still resolving. The selection is retried as
     * those hosters settle, so playback doesn't stay idle forever.
     */
    private val hasPendingVideoFallback = AtomicBoolean(false)

    /**
     * Serializes the pending fallback attempts, which can be triggered concurrently by
     * every hoster that finishes resolving.
     */
    private val pendingVideoFallbackMutex = Mutex()

    /**
     * Postpone a video selection until the hosters that are still resolving have settled.
     *
     * @return true if the fallback was recorded, false if there is nothing left to wait
     * for and the caller has to handle the failure itself.
     */
    private fun recordPendingVideoFallback(source: AnimeSource?): Boolean {
        if (_hosterState.value.none { it is HosterState.Loading }) return false

        hasPendingVideoFallback.set(true)
        // The hoster may have settled between the check above and the flag being set,
        // so always kick off an attempt instead of relying on a later notification.
        viewModelScope.launchIO { retryPendingVideoFallback(source) }
        return true
    }

    /**
     * Retry a selection recorded by [recordPendingVideoFallback]. Called whenever a
     * hoster finishes resolving; once none are left, the failure is surfaced to the
     * player instead of being postponed again.
     */
    private suspend fun retryPendingVideoFallback(source: AnimeSource?) {
        pendingVideoFallbackMutex.withLock {
            if (!hasPendingVideoFallback.get()) return

            val (hosterIdx, videoIdx) = HosterLoader.selectBestVideo(hosterState.value)
            val loaded = if (hosterIdx == -1) {
                false
            } else {
                val video = (hosterState.value[hosterIdx] as HosterState.Ready).videoList[videoIdx]
                try {
                    loadVideo(source, video, hosterIdx, videoIdx)
                } catch (e: ExceptionWithStringResource) {
                    hasPendingVideoFallback.set(false)
                    eventChannel.send(Event.SetVideoLoadError(e))
                    return
                }
            }

            when {
                loaded -> hasPendingVideoFallback.set(false)
                // Some hosters haven't settled yet, so keep waiting for them
                _hosterState.value.any { it is HosterState.Loading } -> {}
                else -> {
                    hasPendingVideoFallback.set(false)
                    eventChannel.send(
                        Event.SetVideoLoadError(
                            ExceptionWithStringResource("No available videos", AYMR.strings.no_available_videos),
                        ),
                    )
                }
            }
        }
    }
    // ANK <--

    /**
     * Set the video list for hosters.
     */
    fun loadHosters(source: AnimeSource, hosterList: List<Hoster>, hosterIndex: Int, videoIndex: Int) {
        val hasFoundPreferredVideo = AtomicBoolean(false)
        // ANK --> Don't carry a postponed selection over from the previous episode
        hasPendingVideoFallback.set(false)
        // ANK <--

        _hosterList.update { _ -> hosterList }
        _hosterExpandedList.update { _ ->
            List(hosterList.size) { true }
        }

        getHosterVideoLinksJob?.cancel()
        getHosterVideoLinksJob = viewModelScope.launchIO {
            // KANSHO -->
            dev.lilrajoo.kansho.servers.ServerPreferences.activeSource = source.id
            dev.lilrajoo.kansho.servers.ServerPreferences.active = anime?.let { a ->
                runCatching { serverPrefs.ranking(source.id, a.id) }.getOrNull()
            }
            // <-- KANSHO
            _hosterState.update { _ ->
                hosterList.map { hoster ->
                    if (hoster.lazy) {
                        HosterState.Idle(hoster.hosterName)
                    } else if (hoster.videoList == null) {
                        HosterState.Loading(hoster.hosterName)
                    } else {
                        val videoList = hoster.videoList!!
                        HosterState.Ready(
                            hoster.hosterName,
                            videoList,
                            List(videoList.size) { Video.State.Queue },
                        )
                    }
                }
            }

            try {
                coroutineScope {
                    hosterList.mapIndexed { hosterIdx, hoster ->
                        async {
                            val hosterState = EpisodeLoader.loadHosterVideos(source, hoster)

                            _hosterState.updateAt(hosterIdx, hosterState)

                            if (hosterState is HosterState.Ready) {
                                if (hosterIdx == hosterIndex) {
                                    hosterState.videoList.getOrNull(videoIndex)?.let {
                                        hasFoundPreferredVideo.set(true)
                                        val success = loadVideo(source, it, hosterIndex, videoIndex)
                                        if (!success) {
                                            hasFoundPreferredVideo.set(false)
                                        }
                                    }
                                }

                                val prefIndex = hosterState.videoList.indexOfFirst { it.preferred }
                                if (prefIndex != -1 && hosterIndex == -1) {
                                    if (hasFoundPreferredVideo.compareAndSet(false, true)) {
                                        if (selectedHosterVideoIndex.value == Pair(-1, -1)) {
                                            val success =
                                                loadVideo(
                                                    source,
                                                    hosterState.videoList[prefIndex],
                                                    hosterIdx,
                                                    prefIndex,
                                                )
                                            if (!success) {
                                                hasFoundPreferredVideo.set(false)
                                            }
                                        }
                                    }
                                }
                            }

                            // ANK --> A postponed selection may be waiting on this hoster
                            retryPendingVideoFallback(source)
                            // ANK <--
                        }
                    }.awaitAll()

                    if (hasFoundPreferredVideo.compareAndSet(false, true)) {
                        val (hosterIdx, videoIdx) = HosterLoader.selectBestVideo(hosterState.value)
                        if (hosterIdx == -1) {
                            throw ExceptionWithStringResource("No available videos", AYMR.strings.no_available_videos)
                        }

                        val video = (hosterState.value[hosterIdx] as HosterState.Ready).videoList[videoIdx]

                        loadVideo(source, video, hosterIdx, videoIdx)
                    }

                    // ANK --> Nothing left to wait for; resolve any postponed selection
                    retryPendingVideoFallback(source)
                    // ANK <--
                }
            } catch (e: CancellationException) {
                _hosterState.update { _ ->
                    hosterList.map { HosterState.Idle(it.hosterName) }
                }

                throw e
            }
        }
    }

    fun setIsStopped(value: Boolean) {
        _isStopped.update { _ -> value }
    }

    fun setCurrentVideoError() {
        val (hosterIdx, videoIdx) = selectedHosterVideoIndex.value
        // KANSHO -->
        val currentHosterState = (hosterState.value.getOrNull(hosterIdx) as? HosterState.Ready) ?: return
        // <-- KANSHO
        val currentVideo = currentHosterState.videoList[videoIdx]

        _hosterState.updateAt(
            hosterIdx,
            currentHosterState.getChangedAt(
                videoIdx,
                currentVideo,
                // ANK -->
                Video.State.Error(Exception("MPV Player video error")),
                // ANK <--
            ),
        )
    }

    fun loadBestVideo(): Boolean {
        // KANSHO -->
        val source = currentSource.value
        if (source == null && _standalone.value == null) return false
        // <-- KANSHO
        val (hosterIdx, videoIdx) = HosterLoader.selectBestVideo(hosterState.value)
        if (hosterIdx == -1) {
            // ANK -->
            // A hoster still resolving (Loading) might still produce a usable candidate,
            // so postpone the selection instead of reporting failure. Returning true
            // without recording it would leave playback idle forever, since loadHosters()
            // already made its own selection and won't make another one.
            return recordPendingVideoFallback(source)
            // ANK <--
        }
        val newVideo = (hosterState.value[hosterIdx] as HosterState.Ready).videoList[videoIdx]
        viewModelScope.launchIO {
            // ANK -->
            // loadVideo() can still exhaust every fallback candidate deep in its own
            // recursion and throw; make sure that surfaces as a graceful close instead
            // of an uncaught exception in this coroutine.
            try {
                if (!loadVideo(source, newVideo, hosterIdx, videoIdx)) {
                    // loadVideo() bailed out because other hosters are still resolving
                    recordPendingVideoFallback(source)
                } else {
                    // KANSHO -->
                    announceSwitch(hosterIdx, videoIdx)
                    // <-- KANSHO
                }
            } catch (e: ExceptionWithStringResource) {
                eventChannel.send(Event.SetVideoLoadError(e))
            }
            // ANK <--
        }
        return true
    }

    private suspend fun loadVideo(source: AnimeSource?, video: Video, hosterIndex: Int, videoIndex: Int): Boolean {
        val selectedHosterState = (_hosterState.value[hosterIndex] as? HosterState.Ready) ?: return false
        updateIsLoadingEpisode(true)

        val oldSelectedIndex = _selectedHosterVideoIndex.value
        _selectedHosterVideoIndex.update { _ -> Pair(hosterIndex, videoIndex) }

        _hosterState.updateAt(
            hosterIndex,
            selectedHosterState.getChangedAt(videoIndex, video, Video.State.LoadVideo),
        )

        // Pause until everything has loaded
        updatePausedState()
        pause()

        val resolvedVideo = if (selectedHosterState.videoState[videoIndex] != Video.State.Ready) {
            HosterLoader.getResolvedVideo(source, video)
        } else {
            video
        }

        if (resolvedVideo == null || resolvedVideo.videoUrl.isEmpty()) {
            if (currentVideo.value == null) {
                _hosterState.updateAt(
                    hosterIndex,
                    selectedHosterState.getChangedAt(videoIndex, video, Video.State.Error(ExceptionWithStringResource("No available videos", AYMR.strings.no_available_videos))),
                )

                val (newHosterIdx, newVideoIdx) = HosterLoader.selectBestVideo(hosterState.value)
                if (newHosterIdx == -1) {
                    if (_hosterState.value.any { it is HosterState.Loading }) {
                        _selectedHosterVideoIndex.update { _ -> Pair(-1, -1) }
                        return false
                    } else {
                        throw ExceptionWithStringResource("No available videos", AYMR.strings.no_available_videos)
                    }
                }

                val newVideo = (hosterState.value[newHosterIdx] as HosterState.Ready).videoList[newVideoIdx]
                // KANSHO -->
                announceSwitch(newHosterIdx, newVideoIdx)
                // <-- KANSHO

                return loadVideo(source, newVideo, newHosterIdx, newVideoIdx)
            } else {
                _selectedHosterVideoIndex.update { _ -> oldSelectedIndex }
                _hosterState.updateAt(
                    hosterIndex,
                    selectedHosterState.getChangedAt(videoIndex, video, Video.State.Error(ExceptionWithStringResource("No available videos", AYMR.strings.no_available_videos))),
                )
                return false
            }
        }

        _hosterState.updateAt(
            hosterIndex,
            selectedHosterState.getChangedAt(videoIndex, resolvedVideo, Video.State.Ready),
        )

        // KANSHO -->
        preparePieces(resolvedVideo)
        // <-- KANSHO
        _currentVideo.update { _ -> resolvedVideo }
        if (hasLoadedTracks.value) {
            clearTracks()
        }

        qualityIndex = Pair(hosterIndex, videoIndex)

        // ANK --> Playback resumed, so drop any postponed selection
        hasPendingVideoFallback.set(false)
        // ANK <--

        // KANSHO -->
        startServerWatchdog()
        // <-- KANSHO
        eventChannel.send(Event.SetVideo(resolvedVideo))
        return true
    }

    // KANSHO -->
    private var serverWatchdog: kotlinx.coroutines.Job? = null
    private val standalonePositions: StandalonePositions = Injekt.get()
    private val _standalone = MutableStateFlow<StandalonePlay?>(null)

    /** The browser video being played; null for library episodes. */
    val standalone = _standalone.asStateFlow()

    /** Where the browser video is, in seconds. Zero until it has played, whatever was playing before. */
    @Volatile
    var standalonePosition = 0L
        private set

    private var resumeChecked = false
    private val _resumeOffer = MutableStateFlow<Int?>(null)

    /** Seconds the user can jump to because they watched this page's video before. */
    val resumeOffer = _resumeOffer.asStateFlow()

    /** Plays a browser video. Its streams act as servers, so the quality list and switching on failure work for it too. */
    fun playStandalone(play: StandalonePlay) {
        val videos = play.videos().ifEmpty { return }
        // The player may still hold a library episode: save it, then let go of it, or the video would overwrite its progress.
        saveCurrentEpisodeWatchingProgress()
        cancelHosterVideoLinksJob()
        serverWatchdog?.cancel()
        episodeId = -1L
        _currentEpisode.update { _ -> null }
        _currentAnime.update { _ -> null }
        _currentSource.update { _ -> null }
        _currentVideo.update { _ -> null }
        updateEpisodeList(emptyList())
        updateHasPreviousEpisode(false)
        updateHasNextEpisode(false)
        dev.lilrajoo.kansho.servers.ServerPreferences.active = null
        dev.lilrajoo.kansho.servers.ServerPreferences.activeSource = 0L

        standalonePosition = 0L
        resumeChecked = false
        _resumeOffer.value = null
        _standalone.value = play
        animeTitle.update { _ -> play.title }
        mediaTitle.update { _ -> play.site }

        resetHosterState()
        clearTracks()
        _hosterList.update { _ -> videos.toHosterList() }
        _hosterExpandedList.update { _ -> listOf(true) }
        _hosterState.update { _ ->
            listOf(HosterState.Ready(Hoster.NO_HOSTER_LIST, videos, List(videos.size) { Video.State.Queue }))
        }
        _isEpisodeOnline.update { _ -> true }
        updateIsLoadingHosters(false)
        updateIsLoadingEpisode(true)
        viewModelScope.launchIO { loadVideo(null, videos.first(), 0, 0) }
    }

    private var pieces: Pair<Video, String?>? = null

    /** A list of pieces to play instead of the address, for browser streams the player can't jump around in. */
    fun piecesFor(video: Video): String? = pieces?.takeIf { it.first === video }?.second

    private suspend fun preparePieces(video: Video) {
        // Only the browser's HLS streams carry this option, see StandalonePlay.videos().
        if (_standalone.value == null || video.mpvArgs.none { it.first == "demuxer-lavf-o" }) return
        val bitrate = video.mpvArgs.firstOrNull { it.first == "hls-bitrate" }?.second?.toLongOrNull()
        val client = Injekt.get<eu.kanade.tachiyomi.network.NetworkHelper>().client.newBuilder()
            .callTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        val list = withIOContext {
            runCatching {
                dev.lilrajoo.kansho.browser.PiecedHls.build(video.videoUrl, bitrate) { url ->
                    val request = okhttp3.Request.Builder().url(url).apply { video.headers?.let(::headers) }.build()
                    client.newCall(request).execute().use { r -> if (r.isSuccessful) r.body.string() else null }
                }
            }.onFailure { logcat(LogPriority.WARN, it) { "Piece list failed" } }.getOrNull()
        }
        logcat(LogPriority.INFO) { if (list == null) "Piece list not used" else "Piece list: ${list.length} characters" }
        pieces = video to list
    }

    fun endStandalone() {
        _standalone.value = null
        _resumeOffer.value = null
    }

    /** Called when a file has loaded: a page watched before starts at 00:00 but offers its old position for a while. */
    fun offerResume() {
        val key = _standalone.value?.resumeKey ?: return
        if (resumeChecked) return
        resumeChecked = true
        val seconds = standalonePositions.get(key) ?: return
        _resumeOffer.value = seconds
        viewModelScope.launch {
            kotlinx.coroutines.delay(15_000L)
            _resumeOffer.compareAndSet(seconds, null)
        }
    }

    fun onResumeOffer() {
        val seconds = _resumeOffer.value ?: return
        _resumeOffer.value = null
        seekTo(seconds)
    }

    private fun onStandaloneSecond(play: StandalonePlay, position: Long) {
        if (isLoadingEpisode.value) return
        standalonePosition = position
        checkManualSkip(position.toInt())
        val key = play.resumeKey ?: return
        // Wait for the offer to go before writing, so looking at the first minute doesn't lose the old position.
        if (position % 5 != 0L || position < 60 || _resumeOffer.value != null || incognitoMode) return
        standalonePositions.set(key, position.toInt(), duration ?: return)
    }

    private val serverTimeoutMs = 25_000L

    private fun rememberServer(hosterIndex: Int, videoIndex: Int) {
        val name = HosterLoader.serverNameOf(hosterState.value, hosterIndex, videoIndex) ?: return
        val animeId = anime?.id ?: return
        viewModelScope.launchIO { runCatching { serverPrefs.remember(animeId, name) } }
    }

    private fun announceSwitch(hosterIndex: Int, videoIndex: Int) {
        val name = HosterLoader.serverNameOf(hosterState.value, hosterIndex, videoIndex) ?: return
        eventChannel.trySend(
            Event.ShowToastString(
                context.applicationContext.stringResource(dev.lilrajoo.kansho.i18n.KSR.strings.server_switched, name),
            ),
        )
    }

    /** No playable stream within [serverTimeoutMs]: treat the server as failed and move to the next one. */
    private fun startServerWatchdog() {
        serverWatchdog?.cancel()
        if (!playerPreferences.switchOnFailure().get()) return
        serverWatchdog = viewModelScope.launchIO {
            kotlinx.coroutines.delay(serverTimeoutMs)
            if (_isLoadingEpisode.value) {
                setCurrentVideoError()
                loadBestVideo()
            }
        }
    }
    // <-- KANSHO

    fun onVideoClicked(hosterIndex: Int, videoIndex: Int) {
        val hosterState = _hosterState.value[hosterIndex] as? HosterState.Ready
        val video = hosterState?.videoList
            ?.getOrNull(videoIndex)
            ?: return // Shouldn't happen, but just in case™

        val videoState = hosterState.videoState
            .getOrNull(videoIndex)
            ?: return

        if (videoState is Video.State.Error) {
            return
        }

        viewModelScope.launchIO {
            val success = loadVideo(currentSource.value, video, hosterIndex, videoIndex)
            if (success) {
                // KANSHO -->
                rememberServer(hosterIndex, videoIndex)
                // <-- KANSHO
                if (sheetShown.value == Sheets.QualityTracks) {
                    dismissSheet()
                }
            }
        }
    }

    fun onHosterClicked(index: Int) {
        when (hosterState.value[index]) {
            is HosterState.Ready -> {
                _hosterExpandedList.updateAt(index, !_hosterExpandedList.value[index])
            }
            is HosterState.Idle -> {
                val hosterName = hosterList.value[index].hosterName
                _hosterState.updateAt(index, HosterState.Loading(hosterName))

                viewModelScope.launchIO {
                    val hosterState = EpisodeLoader.loadHosterVideos(
                        source = currentSource.value!!,
                        hoster = hosterList.value[index],
                        force = true,
                    )
                    _hosterState.updateAt(index, hosterState)

                    // ANK --> A postponed selection may be waiting on this hoster
                    retryPendingVideoFallback(currentSource.value)
                    // ANK <--
                }
            }
            is HosterState.Loading, is HosterState.Error -> {}
        }
    }

    private fun <T> MutableStateFlow<List<T>>.updateAt(index: Int, newValue: T) {
        this.update { values ->
            values.toMutableList().apply {
                this[index] = newValue
            }
        }
    }

    data class EpisodeLoadResult(
        val hosterList: List<Hoster>?,
        val episodeTitle: String,
        val source: AnimeSource,
    )

    suspend fun loadEpisode(episodeId: Long?): EpisodeLoadResult? {
        val anime = anime ?: return null
        val source = sourceManager.getOrStub(anime.source)

        val chosenEpisode = currentPlaylist.value.firstOrNull { ep -> ep.id == episodeId } ?: return null

        _currentEpisode.update { _ -> chosenEpisode }
        updateEpisode(chosenEpisode)

        return withIOContext {
            try {
                val currentEpisode =
                    currentEpisode.value
                        ?: throw ExceptionWithStringResource("No episode loaded", AYMR.strings.no_episode_loaded)
                currentHosterList = EpisodeLoader.getHosters(
                    currentEpisode.toDomainEpisode()!!,
                    anime,
                    source,
                )

                this@PlayerViewModel.episodeId = currentEpisode.id!!
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { e.message ?: "Error getting links" }
                // KANSHO -->
                if (e is dev.lilrajoo.kansho.websource.BrowserOnlyVideoException) {
                    // Without this the previous episode's video would start again under the new name.
                    currentHosterList = null
                    eventChannel.send(Event.SetVideoLoadError(e))
                }
                // <-- KANSHO
            }

            EpisodeLoadResult(
                hosterList = currentHosterList,
                episodeTitle = anime.title + " - " + chosenEpisode.name,
                source = source,
            )
        }
    }

    /**
     * Called every time a second is reached in the player. Used to mark the flag of episode being
     * seen, update tracking services, enqueue downloaded episode deletion and download next episode.
     */
    fun onSecondReached(position: Long) {
        // KANSHO -->
        _standalone.value?.let {
            onStandaloneSecond(it, position)
            return
        }
        // <-- KANSHO
        // ANK -->
        val syncTriggerOpt = syncPreferences.getSyncTriggerOptions()
        val isSyncEnabled = syncPreferences.isSyncEnabled()
        // ANK <--

        if (isLoadingEpisode.value) return
        val currentEp = currentEpisode.value ?: return
        if (episodeId == -1L) return
        val dur = duration ?: return
        if (dur == 0) return
        // KANSHO -->
        checkManualSkip(position.toInt())
        checkUpNext(position.toInt(), dur, currentEp)
        // <-- KANSHO

        // Set netflix-style timeout
        netflixTimeout.value?.let {
            if (it > 0) {
                netflixTimeout.value = it - 1
            } else {
                onSkipIntro()
            }
        }

        val seconds = position * 1000L
        val totalSeconds = dur * 1000L
        currentEp.total_seconds = totalSeconds

        episodePosition = seconds

        // ANK -->
        if (!incognitoMode) {
            // Save last second seen and mark as seen if needed
            currentEp.last_second_seen = seconds

            val progress = playerPreferences.progressPreference().get()
            // KANSHO -->
            val epId = currentEp.id ?: -1L
            var forceSave = false
            // <-- KANSHO
            if (seconds >= totalSeconds * progress && tickGate.takeCompletion(epId)) {
                // KANSHO -->
                forceSave = true
                // <-- KANSHO
                updateEpisodeProgressOnComplete(currentEp)

                // SY -->
                // Check if syncing is enabled for episode seen:
                if (isSyncEnabled && syncTriggerOpt.syncOnEpisodeSeen) {
                    SyncDataJob.startNow(Injekt.get<Application>())
                }
                // SY <--
            }
            // ANK <--

            // KANSHO -->
            if (forceSave || tickGate.shouldSave(epId, seconds)) {
                tickGate.markSaved(epId, seconds)
                saveWatchingProgress(currentEp)
            }
            // <-- KANSHO

            // SY -->
            // Check if syncing is enabled for episode open:
            if (isSyncEnabled && syncTriggerOpt.syncOnEpisodeOpen && currentEp.last_second_seen == 0L) {
                SyncDataJob.startNow(Injekt.get<Application>())
            }
            // SY <--
        }

        val inDownloadRange = seconds.toDouble() / totalSeconds > 0.35
        // KANSHO -->
        if (inDownloadRange && tickGate.takeDownloadAhead(currentEp.id ?: -1L)) {
            // <-- KANSHO
            downloadNextEpisodes()
        }
    }

    // KANSHO -->
    private val tickGate = dev.lilrajoo.kansho.player.EpisodeTickGate()
    // <-- KANSHO

    private fun updateEpisodeProgressOnComplete(currentEp: Episode) {
        currentEp.seen = true
        updateTrackEpisodeSeen(currentEp)
        deleteEpisodeIfNeeded(currentEp)

        val markDuplicateAsSeen = libraryPreferences.markDuplicateReadChapterAsRead().get()
            .contains(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_EXISTING)
        if (!markDuplicateAsSeen) return

        val duplicateUnseenEpisodes = unfilteredEpisodeList
            .mapNotNull { episode ->
                if (
                    !episode.seen &&
                    episode.isRecognizedNumber &&
                    episode.episodeNumber.toFloat() == currentEp.episode_number
                ) {
                    EpisodeUpdate(id = episode.id, read = true)
                        // KMK -->
                        .also { deleteDupChapterIfNeeded(episode.copy(read = true).toDbEpisode()) }
                    // KMK <--
                } else {
                    null
                }
            }

        if (duplicateUnseenEpisodes.isNotEmpty()) {
            viewModelScope.launchNonCancellable {
                updateEpisode.awaitAll(duplicateUnseenEpisodes)
            }
        }
    }

    private fun downloadNextEpisodes() {
        if (downloadAheadAmount == 0) return
        val anime = anime ?: return

        // Only download ahead if current + next episode is already downloaded too to avoid jank
        if (getCurrentEpisodeIndex() == currentPlaylist.value.lastIndex) return
        val currentEpisode = currentEpisode.value ?: return

        val nextEpisode = currentPlaylist.value[getCurrentEpisodeIndex() + 1]

        viewModelScope.launchIO {
            val episodesAreDownloaded =
                EpisodeLoader.isDownload(currentEpisode.toDomainEpisode()!!, anime) &&
                    EpisodeLoader.isDownload(nextEpisode.toDomainEpisode()!!, anime)

            if (!episodesAreDownloaded) return@launchIO

            val episodesToDownload = getNextChapters.await(anime.id, nextEpisode.id!!)
                .run {
                    if (playerPreferences.skipDupe().get()) {
                        removeDuplicates(nextEpisode.toDomainEpisode()!!)
                    } else {
                        this
                    }
                }
                .take(downloadAheadAmount)
            downloadManager.downloadEpisodes(anime, episodesToDownload)
        }
    }

    /**
     * Determines if deleting option is enabled and nth to last episode actually exists.
     * If both conditions are satisfied enqueues episode for delete.
     *
     * This deletes chapters from reading list (filtered, unduplicated if any set).
     *
     * @param chosenEpisode current episode, which is going to be marked as seen.
     */
    private fun deleteEpisodeIfNeeded(chosenEpisode: Episode) {
        // Determine which episode should be deleted and enqueue
        val currentEpisodePosition = currentPlaylist.value.indexOf(chosenEpisode)
        val removeAfterSeenSlots = downloadPreferences.removeAfterReadSlots().get()
        val episodeToDelete = currentPlaylist.value.getOrNull(
            currentEpisodePosition - removeAfterSeenSlots,
        )
        // If episode is completely seen no need to download it
        episodeToDownload = null

        // Check if deleting option is enabled and episode exists
        if (removeAfterSeenSlots != -1 && episodeToDelete != null) {
            enqueueDeleteSeenEpisodes(episodeToDelete)
        }
    }

    // KMK -->
    /**
     * Deletes duplicate chapters when `removeAfterReadSlots` = "Last read chapter" (0).
     *
     * Ignore the case where `removeAfterReadSlots` > 0 while `skipDupe` = true as we don't know
     * where the chapters to be deleted are in the filtered [filterEpisodeList].
     *
     * For the case where `skipDupe` = false, chapters at should be deleted normally by [deleteEpisodeIfNeeded]
     * based on the `removeAfterReadSlots` offset while the user is reading sequentially.
     */
    private fun deleteDupChapterIfNeeded(chosenEpisode: Episode) {
        val removeAfterSeenSlots = downloadPreferences.removeAfterReadSlots().get()
        if (removeAfterSeenSlots != 0) return
        enqueueDeleteSeenEpisodes(chosenEpisode)
    }
    // KMK <--

    fun saveCurrentEpisodeWatchingProgress() {
        currentEpisode.value?.let { saveWatchingProgress(it) }
    }

    /**
     * Called when episode is changed in player or when activity is paused.
     */
    private fun saveWatchingProgress(episode: Episode) {
        // ANK -->
        // Read now: init for another anime (onNewIntent) can change incognitoMode while this save runs
        val incognito = incognitoMode
        viewModelScope.launchNonCancellable {
            saveEpisodeProgress(episode, incognito)
            saveEpisodeHistory(episode, incognito)
        }
        // ANK <--
    }

    // ANK -->
    /**
     * Saves this [episode] progress (last second seen and whether it's seen).
     * If [incognito] mode isn't on
     */
    private suspend fun saveEpisodeProgress(episode: Episode, incognito: Boolean) {
        if (!incognito) {
            // ANK <--
            updateEpisode.await(
                EpisodeUpdate(
                    id = episode.id!!,
                    read = episode.seen,
                    bookmark = episode.bookmark,
                    fillermark = episode.fillermark,
                    lastPageRead = episode.last_second_seen,
                    totalPages = episode.total_seconds,
                ),
            )
        }
    }

    // ANK -->
    /**
     * Saves this [episode] last seen history if [incognito] mode isn't on.
     */
    private suspend fun saveEpisodeHistory(episode: Episode, incognito: Boolean) {
        if (!incognito) {
            // ANK <--
            val episodeId = episode.id!!
            val seenAt = Date()
            upsertHistory.await(
                HistoryUpdate(episodeId, seenAt, 0),
            )
        }
    }

    /**
     * Bookmarks the currently active episode.
     */
    fun bookmarkEpisode(episodeId: Long?, bookmarked: Boolean) {
        viewModelScope.launchNonCancellable {
            updateEpisode.await(
                EpisodeUpdate(
                    id = episodeId!!,
                    bookmark = bookmarked,
                ),
            )
        }
    }

    /**
     * Fillermarks the currently active episode.
     */
    fun fillermarkEpisode(episodeId: Long?, fillermarked: Boolean) {
        viewModelScope.launchNonCancellable {
            updateEpisode.await(
                EpisodeUpdate(
                    id = episodeId!!,
                    fillermark = fillermarked,
                ),
            )
        }
    }

    fun takeScreenshot(cachePath: String, showSubtitles: Boolean): InputStream? {
        val filename = cachePath + "/${System.currentTimeMillis()}_mpv_screenshot_tmp.png"
        val subtitleFlag = if (showSubtitles) "subtitles" else "video"

        mpv.command("screenshot-to-file", filename, subtitleFlag)
        val tempFile = File(filename).takeIf { it.exists() } ?: return null
        val newFile = File("$cachePath/mpv_screenshot.png")

        newFile.delete()
        tempFile.renameTo(newFile)
        return newFile.takeIf { it.exists() }?.inputStream()
    }

    /**
     * Saves the screenshot on the pictures directory and notifies the UI of the result.
     * There's also a notification to allow sharing the image somewhere else or deleting it.
     */
    fun saveImage(imageStream: () -> InputStream, timePos: Int?) {
        val anime = anime ?: return

        val context = Injekt.get<Application>()
        val notifier = SaveImageNotifier(context)
        notifier.onClear()

        val seconds = timePos?.let { Utils.prettyTime(it) } ?: return
        val filename = generateFilename(anime, seconds) ?: return

        // Pictures directory.
        val relativePath = if (playerPreferences.folderPerAnime().get()) {
            DiskUtil.buildValidFilename(anime.title)
        } else {
            ""
        }

        // Copy file in background.
        viewModelScope.launchNonCancellable {
            try {
                val uri = imageSaver.save(
                    image = Image.Page(
                        inputStream = imageStream,
                        name = filename,
                        location = Location.Pictures.create(relativePath),
                    ),
                )
                notifier.onComplete(uri)
                eventChannel.send(Event.SavedImage(SaveImageResult.Success(uri)))
            } catch (e: Throwable) {
                notifier.onError(e.message)
                eventChannel.send(Event.SavedImage(SaveImageResult.Error(e)))
            }
        }
    }

    /**
     * Shares the screenshot and notifies the UI with the path of the file to share.
     * The image must be first copied to the internal partition because there are many possible
     * formats it can come from, like a zipped chapter, in which case it's not possible to directly
     * get a path to the file, and it has to be decompressed somewhere first. Only the last shared
     * image will be kept so it won't be taking lots of internal disk space.
     */
    fun shareImage(imageStream: () -> InputStream, timePos: Int?) {
        val anime = anime ?: return

        val context = Injekt.get<Application>()
        val destDir = context.cacheImageDir

        val seconds = timePos?.let { Utils.prettyTime(it) } ?: return
        val filename = generateFilename(anime, seconds) ?: return

        try {
            viewModelScope.launchIO {
                destDir.deleteRecursively()
                val uri = imageSaver.save(
                    image = Image.Page(
                        inputStream = imageStream,
                        name = filename,
                        location = Location.Cache,
                    ),
                )
                eventChannel.send(Event.ShareImage(uri, seconds))
            }
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR, e)
        }
    }

    /**
     * Sets the screenshot as art and notifies the UI of the result.
     */
    fun setAsCover(artType: ArtType, imageStream: () -> InputStream) {
        val anime = anime ?: return
        val episode = currentEpisode.value ?: return

        viewModelScope.launchNonCancellable {
            val result = try {
                when (artType) {
                    ArtType.Cover -> anime.editCover(Injekt.get(), imageStream())
                    ArtType.Background -> anime.editBackground(Injekt.get(), imageStream())
                    ArtType.Thumbnail -> episode.editThumbnail(anime, Injekt.get(), imageStream())
                }

                if (anime.isLocal() || anime.favorite) {
                    SetAsCover.Success
                } else {
                    SetAsCover.AddToLibraryFirst
                }
            } catch (_: Exception) {
                SetAsCover.Error
            }
            eventChannel.send(Event.SetCoverResult(result, artType))
        }
    }

    /**
     * Results of the save image feature.
     */
    sealed class SaveImageResult {
        class Success(val uri: Uri) : SaveImageResult()
        class Error(val error: Throwable) : SaveImageResult()
    }

    private fun updateTrackEpisodeSeen(episode: Episode) {
        if (incognitoMode) return
        if (!trackPreferences.autoUpdateTrack().get()) return

        val anime = anime ?: return
        val context = Injekt.get<Application>()

        viewModelScope.launchNonCancellable {
            trackEpisode.await(context, anime.id, episode.episode_number.toDouble())
        }
    }

    /**
     * Enqueues this [episode] to be deleted when [deletePendingEpisodes] is called. The download
     * manager handles persisting it across process deaths.
     */
    private fun enqueueDeleteSeenEpisodes(episode: Episode) {
        if (!episode.seen) return
        val anime = anime ?: return
        viewModelScope.launchNonCancellable {
            downloadManager.enqueueEpisodesToDelete(listOf(episode.toDomainEpisode()!!), anime)
        }
    }

    /**
     * Deletes all the pending episodes. This operation will run in a background thread and errors
     * are ignored.
     */
    fun deletePendingEpisodes() {
        viewModelScope.launchNonCancellable {
            downloadManager.deletePendingEpisodes()
        }
    }

    /**
     * Returns the skipIntroLength used by this anime or the default one.
     */
    private fun getAnimeSkipIntroLength(): Int {
        val default = gesturePreferences.defaultIntroLength().get()
        val anime = anime ?: return default
        val skipIntroLength = anime.skipIntroLength
        val skipIntroDisable = anime.skipIntroDisable
        return when {
            skipIntroDisable -> 0
            skipIntroLength <= 0 -> default
            else -> anime.skipIntroLength
        }
    }

    /**
     * Updates the skipIntroLength for the open anime.
     */
    fun setAnimeSkipIntroLength(skipIntroLength: Long) {
        val anime = anime ?: return
        if (!anime.favorite) return
        // Skip unnecessary database operation
        if (skipIntroLength == getAnimeSkipIntroLength().toLong()) return
        viewModelScope.launchIO {
            setAnimeViewerFlags.awaitSetSkipIntroLength(anime.id, skipIntroLength)
            _currentAnime.update { _ -> getAnime.await(anime.id) }
        }
    }

    /**
     * Generate a filename for the given [anime] and [timePos]
     */
    private fun generateFilename(
        anime: Anime,
        timePos: String,
    ): String? {
        val episode = currentEpisode.value ?: return null
        val filenameSuffix = " - $timePos"
        return DiskUtil.buildValidFilename(
            "${anime.title} - ${episode.name}".takeBytes(
                DiskUtil.MAX_FILE_NAME_BYTES - filenameSuffix.byteSize(),
            ),
        ) + filenameSuffix
    }

    /**
     * Returns the response of the AniSkipApi for this episode.
     * just works if tracking is enabled.
     */
    suspend fun aniSkipResponse(playerDuration: Int?): List<TimeStamp>? {
        val animeId = anime?.id ?: return null
        val trackerManager = Injekt.get<TrackerManager>()
        var malId: Long?
        val episodeNumber = currentEpisode.value?.episode_number?.toInt() ?: return null
        if (getTracks.await(animeId).isEmpty()) {
            logcat { "AniSkip: No tracks found for anime $animeId" }
            return null
        }

        getTracks.await(animeId).forEach { track ->
            val tracker = trackerManager.get(track.trackerId)
            malId = when (tracker) {
                is MyAnimeList -> track.remoteId
                is Anilist -> AniSkipApi().getMalIdFromAL(track.remoteId)
                else -> null
            }
            val duration = playerDuration ?: return null
            return malId?.let {
                AniSkipApi().getResult(it.toInt(), episodeNumber, duration.toLong())
            }
        }
        return null
    }

    val introSkipEnabled = playerPreferences.enableSkipIntro().get()
    private val autoSkip = playerPreferences.autoSkipIntro().get()
    private val netflixStyle = playerPreferences.enableNetflixStyleIntroSkip().get()

    private val defaultWaitingTime = playerPreferences.waitingTimeIntroSkip().get()

    // KANSHO -->
    private val skipIntroPrefs: SkipIntroPreferences = Injekt.get()
    private val playerMemory: PlayerMemoryPreferences = Injekt.get()

    /** The parts the source or AniSkip marked; those have a skip button of their own. */
    private var stampedKinds: Set<SkipKind> = emptySet()
    private var chapterHandled = false
    private val autoSkipped = mutableSetOf<SkipKind>()

    private val _introTimes = MutableStateFlow(IntroTimes())
    val introTimes = _introTimes.asStateFlow()

    private val manualSkipWindow = MutableStateFlow<SkipWindow?>(null)

    /** True for a few seconds: the skip button then shows without the controls. */
    private val _manualSkipFresh = MutableStateFlow(false)
    val manualSkipFresh = _manualSkipFresh.asStateFlow()

    private val onlineIntroTimes by lazy { OnlineIntroTimes(Injekt.get<NetworkHelper>().nonCloudflareClient) }
    private var onlineTimes: List<SkipWindow> = emptyList()
    private var onlineTimesFor: Any? = null
    private var onlineTimesJob: Job? = null

    /** The credits as the source or AniSkip gives them. */
    private var stampedCredits: SkipWindow? = null

    private val upNext = UpNext()
    private val _upNextCard = MutableStateFlow<UpNextCard?>(null)
    val upNextCard = _upNextCard.asStateFlow()

    /** The user closed the "Up next" card, so the episode's end must not start another one. */
    val upNextCancelled: Boolean get() = upNext.cancelled

    /** The label of the manual skip button, or null when none is due. AniSkip's own button comes first. */
    val manualSkipText = manualSkipWindow.map { w ->
        w?.let {
            context.applicationContext.stringResource(
                when (it.kind) {
                    SkipKind.Recap -> KSR.strings.skip_button_recap
                    SkipKind.Intro -> KSR.strings.skip_button_intro
                    SkipKind.Outro -> KSR.strings.skip_button_outro
                },
            )
        }
    }

    /** Called once per file load, before the source's and AniSkip's marks are added. */
    fun loadIntroTimes() {
        stampedKinds = emptySet()
        autoSkipped.clear()
        manualSkipWindow.value = null
        stampedCredits = null
        _upNextCard.value = null
        upNext.begin(currentEpisode.value?.id)
        _introTimes.value = anime?.takeIf { _standalone.value == null }?.let { skipIntroPrefs.get(it.id) } ?: IntroTimes()
        findIntroTimes()
    }

    /** Asks online where the intro and credits are, unless that is turned off or browsing is private. */
    private fun findIntroTimes() {
        val key = playingKey() ?: return
        if (onlineTimesFor == key) return
        onlineTimesFor = key
        onlineTimes = emptyList()
        // A server that never got going, or a failed request, is no answer: the next file load asks again.
        fun askAgain() {
            if (onlineTimesFor == key) onlineTimesFor = null
        }
        onlineTimesJob?.cancel()
        val private = incognitoMode || _standalone.value?.let { it.resumeKey == null } == true
        if (private || !introSkipEnabled || !playerPreferences.onlineIntroTimes().get()) return
        onlineTimesJob = viewModelScope.launchIO {
            try {
                // The length can come a little after the file is opened.
                val length = kotlinx.coroutines.withTimeoutOrNull(15_000L) {
                    while ((duration ?: 0) <= 0) delay(250)
                    duration
                } ?: return@launchIO askAgain()
                val query = subtitleQuery().copy(alternatives = alternativeTitles())
                val episode = query.episode ?: return@launchIO
                val (id, season) = onlineSubtitles.showId(query) ?: return@launchIO
                val found = onlineIntroTimes.find(id, season, episode, length)
                if (playingKey() == key) onlineTimes = found
                logcat(LogPriority.INFO) { "Intro times for season $season episode $episode of $length s: ${found.joinToString { "${it.kind} ${it.start}-${it.end}" }}" }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                askAgain()
                logcat(LogPriority.INFO) { "No intro times: ${e.message}" }
            }
        }
    }

    private fun skipWindows() = SkipPicker.windows(_introTimes.value, onlineTimes)

    private fun checkUpNext(position: Int, duration: Int, episode: Episode) {
        val next = nextEpisodeName()
        if (next == null || _sleepAtEnd.value || !playerPreferences.upNextCard().get()) {
            _upNextCard.value = null
            return
        }
        val credits = stampedCredits ?: skipWindows().firstOrNull { it.kind == SkipKind.Outro }
        when (val step = upNext.tick(position, duration, credits, playerPreferences.autoplayEnabled().get())) {
            UpNext.Step.Hidden -> _upNextCard.value = null
            is UpNext.Step.Show -> _upNextCard.value = UpNextCard(next, step.seconds)
            UpNext.Step.Play -> playUpNext(episode, autoPlay = true)
        }
    }

    private fun nextEpisodeName(): String? =
        if (_standalone.value != null) null else currentPlaylist.value.getOrNull(getCurrentEpisodeIndex() + 1)?.name

    fun playUpNext() {
        playUpNext(currentEpisode.value ?: return, autoPlay = false)
    }

    private fun playUpNext(episode: Episode, autoPlay: Boolean) {
        upNext.play()
        _upNextCard.value = null
        // Only the credits were left, so the episode counts as watched whatever its share of the length is.
        if (!incognitoMode && tickGate.takeCompletion(episode.id ?: -1L)) {
            updateEpisodeProgressOnComplete(episode)
            viewModelScope.launchNonCancellable { saveWatchingProgress(episode) }
        }
        changeEpisode(previous = false, autoPlay = autoPlay)
    }

    /** The next episode is on its way; its server can take a while, and the card would stay over the loading screen. */
    fun hideUpNext() {
        _upNextCard.value = null
    }

    fun cancelUpNext() {
        upNext.cancel()
        _upNextCard.value = null
    }

    fun markIntro(kind: SkipKind, start: Boolean) {
        val id = anime?.id ?: return
        val now = pos ?: return
        val cur = skipIntroPrefs.get(id)
        val (s, e) = if (kind == SkipKind.Intro) cur.introStart to cur.introEnd else cur.outroStart to cur.outroEnd
        val newStart = if (start) now else s
        val newEnd = if (start) e else now
        if (newStart != null && newEnd != null && newEnd <= newStart) {
            eventChannel.trySend(
                Event.ShowToastString(context.applicationContext.stringResource(KSR.strings.skip_end_before_start)),
            )
            return
        }
        _introTimes.value = skipIntroPrefs.update(id) {
            if (kind == SkipKind.Intro) it.copy(introStart = newStart, introEnd = newEnd) else it.copy(outroStart = newStart, outroEnd = newEnd)
        }
        eventChannel.trySend(
            Event.ShowToastString(
                context.applicationContext.stringResource(KSR.strings.skip_marked, DateUtils.formatElapsedTime(now.toLong())),
            ),
        )
    }

    fun setAutoSkipIntro(enabled: Boolean) {
        val id = anime?.id ?: return
        _introTimes.value = skipIntroPrefs.update(id) { it.copy(auto = enabled) }
    }

    fun onManualSkip() {
        val window = manualSkipWindow.value ?: return
        manualSkipWindow.value = null
        seekTo(window.end)
    }

    private fun checkManualSkip(position: Int) {
        if (!introSkipEnabled) return
        // Credits that end the video are the "Up next" card's business; skipping them would only end the episode.
        val window = SkipPicker.pick(skipWindows().filter { it.kind !in stampedKinds }, position)
            ?.takeUnless { it.kind == SkipKind.Outro && UpNext.endsWithCredits(it, duration ?: 0) }
        val auto = _introTimes.value.auto || (autoSkip && window in onlineTimes)
        if (window != null && auto && window.isFresh(position) && autoSkipped.add(window.kind)) {
            seekTo(window.end)
            manualSkipWindow.value = null
        } else {
            _manualSkipFresh.value = window?.isFresh(position) == true
            manualSkipWindow.value = window
        }
    }
    // <-- KANSHO

    fun onChapterChanged(chapterIndex: Int?) {
        // KANSHO -->
        chapterHandled = true
        // <-- KANSHO
        if (chapterIndex == null) return
        if (!introSkipEnabled) return

        val chapterList = (mpv.getPropertyNode("chapter-list")?.toObject<List<ChapterNode>>(json) ?: emptyList())
        val chapter = chapterList.getOrNull(chapterIndex) ?: return
        val chapterType = chapter.chapterType

        if (chapterType == ChapterType.Other) {
            _skipIntroText.update { _ -> null }
            netflixTimeout.update { _ -> null }
        } else {
            if (netflixStyle) {
                // show a toast with the seconds before the skip
                eventChannel.trySend(
                    Event.ShowToastString(
                        "Skip Intro: ${context.applicationContext.stringResource(
                            AYMR.strings.player_aniskip_dontskip_toast,
                            chapter.chapterTitle,
                            defaultWaitingTime,
                        )}",
                    ),
                )
                _skipIntroText.update { _ ->
                    context.applicationContext.stringResource(AYMR.strings.player_aniskip_dontskip)
                }
                netflixTimeout.update { _ -> defaultWaitingTime }
            } else if (autoSkip) {
                skipIntro(chapter.chapterTitle)
            } else {
                updateSkipIntroButton(chapterType)
            }
        }
    }

    private fun skipIntro(chapterName: String) {
        mpv.command("add", "chapter", "1")
        showSeekText(true, context.applicationContext.stringResource(AYMR.strings.player_intro_skipped, chapterName))
    }

    private fun updateSkipIntroButton(chapterType: ChapterType) {
        val skipButtonString = chapterType.getStringRes()

        _skipIntroText.update { _ ->
            skipButtonString?.let {
                context.applicationContext.stringResource(
                    AYMR.strings.player_skip_action,
                    context.applicationContext.stringResource(skipButtonString),
                )
            }
        }
    }

    fun onSkipIntro() {
        val chapterIndex = mpv.getPropertyInt("chapter") ?: return
        val chapterList = (mpv.getPropertyNode("chapter-list")?.toObject<List<ChapterNode>>(json) ?: emptyList())
        val chapter = chapterList.getOrNull(chapterIndex) ?: return

        if ((netflixTimeout.value ?: 0) > 0 && netflixStyle) {
            netflixTimeout.update { _ -> null }
            updateSkipIntroButton(chapter.chapterType)
            return
        }

        netflixTimeout.update { _ -> null }
        skipIntro(chapter.chapterTitle)
    }

    fun setPrimaryCustomButtonTitle(button: CustomButton) {
        _primaryButtonTitle.update { _ -> button.name }
    }

    sealed class Event {
        data class SetCoverResult(val result: SetAsCover, val artType: ArtType) : Event()
        data class SavedImage(val result: SaveImageResult) : Event()
        data class ShareImage(val uri: Uri, val seconds: String) : Event()
        data class ShowToast(val stringResource: StringResource) : Event()
        data class ShowToastString(val string: String) : Event()
        data class ChangeEpisode(val episodeId: Long, val autoPlay: Boolean) : Event()
        data class SetVideo(val video: Video?) : Event()
        data class SetStatusBar(val show: Boolean) : Event()
        data class SetBrightness(val brightness: Float) : Event()
        data class ChangeVideoAspect(val aspect: VideoAspect) : Event()
        data object CycleRotations : Event()
        data object ToggleKeyboard : Event()
        data class SetKeyboard(val show: Boolean) : Event()
        // ANK -->
        data class SetVideoLoadError(val error: Throwable) : Event()
        // ANK <--
    }
}

private val FONT_EXTENSION_REGEX = Regex($$""".*\.[ot]tf$""")

fun CustomButton.execute(mpv: MPV) {
    mpv.command("script-message", "call_button_$id")
}

fun CustomButton.executeLongPress(mpv: MPV) {
    mpv.command("script-message", "call_button_${id}_long")
}

fun Float.normalize(inMin: Float, inMax: Float, outMin: Float, outMax: Float): Float {
    return (this - inMin) * (outMax - outMin) / (inMax - inMin) + outMin
}
