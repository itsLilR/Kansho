package dev.lilrajoo.kansho.player

import android.net.Uri
import androidx.lifecycle.viewModelScope
import dev.lilrajoo.kansho.i18n.KSR
import eu.kanade.domain.anime.interactor.GetSeriesLanguage
import eu.kanade.domain.anime.interactor.SetSeriesLanguage
import eu.kanade.domain.anime.interactor.rememberableLanguage
import eu.kanade.presentation.util.parseCommaSeparatedList
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.player.PlayerViewModel.Event
import eu.kanade.tachiyomi.ui.player.TrackState
import eu.kanade.tachiyomi.ui.player.VideoTrack
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import eu.kanade.tachiyomi.util.system.connectivityManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import logcat.LogPriority
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.track.interactor.GetTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/** Subtitles found online, their timing, and the subtitle, audio and speed remembered for a show. */
class PlayerSubtitles(private val host: PlayerHost) {
    private val context get() = host.context
    private val mpv get() = host.mpv
    private val viewModelScope get() = host.scope
    private val anime get() = host.anime
    private val currentAnime get() = host.currentAnime
    private val currentEpisode get() = host.currentEpisode
    private val currentSource get() = host.currentSource
    private val currentVideo get() = host.currentVideo
    private val currentPlaylist get() = host.currentPlaylist
    private val standalone get() = host.standalone
    private val isLoadingEpisode get() = host.isLoadingEpisode
    private val externalSubtitleTracks get() = host.externalSubtitleTracks
    private val pos get() = host.pos
    private val duration get() = host.duration
    private val incognitoMode get() = host.incognitoMode
    private val eventChannel get() = host.events

    private val subtitlePreferences: SubtitlePreferences = Injekt.get()
    private val playerMemory: PlayerMemoryPreferences = Injekt.get()
    private val standalonePositions: StandalonePositions = Injekt.get()
    private val getSeriesLanguage: GetSeriesLanguage = Injekt.get()
    private val setSeriesLanguage: SetSeriesLanguage = Injekt.get()
    private val getCategories: GetCategories = Injekt.get()
    private val getTracks: GetTracks = Injekt.get()

    private fun selectSub(track: VideoTrack) = host.selectSub(track)
    private fun selectAudio(track: VideoTrack) = host.selectAudio(track)
    private fun onTrackLoadedFailure(url: String) = host.onTrackLoadedFailure(url)
    private fun updateSubtitleTrackAt(index: Int, transform: (VideoTrack.External) -> VideoTrack.External) =
        host.updateSubtitleTrackAt(index, transform)

    val onlineSubtitles by lazy { OnlineSubtitles(Injekt.get<NetworkHelper>().nonCloudflareClient, context.cacheDir) }

    private var subtitlesFor: Any? = null
    private var addedTracks = emptyList<Track>()
    private var pickedSubtitleUrl: String? = null

    /** The video being played, whichever of its streams is used. */
    fun playingKey(): Any? = standalone.value ?: currentEpisode.value?.id

    /** Subtitle choice for a browser video, kept while it plays so another quality doesn't undo it. */
    private var pageMemory = PlayerMemory()
    private var pageMemoryFor: Any? = null

    fun updateMemory(change: (PlayerMemory) -> PlayerMemory) {
        val animeId = currentAnime.value?.id
        if (animeId != null) return playerMemory.update(animeId, change)
        val key = playingKey()
        pageMemory = change(if (pageMemoryFor == key) pageMemory else PlayerMemory())
        pageMemoryFor = key
        standalone.value?.resumeKey?.let { standalonePositions.setSubtitlesOff(it, pageMemory.subOff) }
    }

    fun addedSubtitles() = addedTracks.takeIf { subtitlesFor == playingKey() }.orEmpty()

    private fun rememberPicked(url: String?) {
        val key = playingKey()
        if (subtitlesFor != key) addedTracks = emptyList()
        subtitlesFor = key
        pickedSubtitleUrl = url
    }

    /** The show and episode being played, as far as they can be told, to look subtitles up. */
    fun subtitleQuery(): SubtitleQuery {
        standalone.value?.let { return SubtitleQuery.guess(it.pageTitle, it.pageUrl, it.title) }
        val show = currentAnime.value?.title.orEmpty()
        val episode = currentEpisode.value ?: return SubtitleQuery(show)
        return SubtitleQuery.forEpisode(show, episode.name, episode.url, episode.episode_number, currentPlaylist.value.size == 1)
    }

    /** The job that looks for subtitles or lines them up with the sound; only one video is played at a time. */
    private var subtitleJob: Job? = null
    private var subtitleJobFor: Any? = null
    private var searchedFor: Any? = null

    /** Subtitle files with corrected timing, by the address of the original. */
    private val timedFiles = java.util.concurrent.ConcurrentHashMap<String, File>()

    /** Finds subtitles online when the video has none in a wanted language, unless that is turned off or browsing is private. */
    fun findSubtitles(languages: List<String>, hasTracks: Boolean, audioLanguages: List<String>) {
        val key = playingKey() ?: return
        val private = incognitoMode || standalone.value?.let { it.resumeKey == null } == true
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
        val page = standalone.value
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
    suspend fun alternativeTitles(): List<String> {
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
                    is VideoTrack.External -> onlineSubtitles.download(track.data.url, standalone.value?.subtitleHeaders?.get(track.data.url).orEmpty())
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
            host.addSubtitleTrack(new)
            selectSub(new)
        } else {
            selectSub(existing)
        }
    }

    /** Subtitles saved to a file before the player opens them, by address; see [OnlineSubtitles.download]. */
    private val subtitleFiles = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun openableSubtitle(url: String): String? {
        timedFiles[url]?.takeIf { it.exists() }?.let { return it.absolutePath.also { path -> subtitleFiles[url] = path } }
        val headers = standalone.value?.subtitleHeaders?.get(url)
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

    /** What is remembered for the show or page being loaded. */
    class Choices(val picked: VideoTrack.External?, val off: Boolean, val sub: String?, val audio: String?)

    /** Called when a video's tracks are listed: applies the remembered speed and returns the remembered tracks. */
    fun onTracks(externalSubs: List<VideoTrack.External>): Choices {
        if (subtitleJobFor != playingKey()) subtitleJob?.cancel() // it was for the previous video
        val seriesLang = currentAnime.value?.id?.let { id ->
            runBlocking { runCatching { getSeriesLanguage.await(id) }.getOrNull() }
        }
        val memory = currentAnime.value?.id?.let { playerMemory.get(it) }
            ?: pageMemory.takeIf { pageMemoryFor == playingKey() }
            ?: PlayerMemory(subOff = standalone.value?.resumeKey?.let(standalonePositions::subtitlesOff) == true)
        memory.speed?.let { mpv.setPropertyFloat("speed", it) }
        // Another quality of the same video keeps the subtitle the user picked.
        val picked = externalSubs.firstOrNull { it.data.url == pickedSubtitleUrl && subtitlesFor == playingKey() }
        return Choices(picked, memory.subOff, memory.sub ?: seriesLang?.sub, memory.audio ?: seriesLang?.audio)
    }

    fun onSubtitleAdded(path: String, uri: Uri) {
        addedFiles[path] = uri
    }

    /** Whether [file] is the saved copy of the subtitle at [url]. */
    fun isFileOf(url: String, file: String) = subtitleFiles[url] == file
}
