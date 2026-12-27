package dev.lilrajoo.kansho.player

import android.text.format.DateUtils
import androidx.lifecycle.viewModelScope
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.skipintro.IntroTimes
import dev.lilrajoo.kansho.skipintro.OnlineIntroTimes
import dev.lilrajoo.kansho.skipintro.SkipIntroPreferences
import dev.lilrajoo.kansho.skipintro.SkipKind
import dev.lilrajoo.kansho.skipintro.SkipPicker
import dev.lilrajoo.kansho.skipintro.SkipWindow
import eu.kanade.tachiyomi.animesource.model.ChapterType
import eu.kanade.tachiyomi.animesource.model.TimeStamp
import eu.kanade.tachiyomi.data.database.models.Episode
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.ui.player.PlayerViewModel.Event
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.coroutines.cancellation.CancellationException

/** Skipping intros and credits, and the "Up next" card. */
class PlayerSkip(private val host: PlayerHost, private val subtitles: PlayerSubtitles) {
    private val context get() = host.context
    private val viewModelScope get() = host.scope
    private val anime get() = host.anime
    private val currentEpisode get() = host.currentEpisode
    private val currentPlaylist get() = host.currentPlaylist
    private val standalone get() = host.standalone
    private val pos get() = host.pos
    private val duration get() = host.duration
    private val incognitoMode get() = host.incognitoMode
    private val introSkipEnabled get() = host.introSkipEnabled
    private val eventChannel get() = host.events

    private val playerPreferences: PlayerPreferences = Injekt.get()
    private val autoSkip = playerPreferences.autoSkipIntro().get()
    private val onlineSubtitles get() = subtitles.onlineSubtitles

    private fun playingKey() = subtitles.playingKey()
    private fun subtitleQuery() = subtitles.subtitleQuery()
    private suspend fun alternativeTitles() = subtitles.alternativeTitles()
    private fun seekTo(seconds: Int) = host.seekTo(seconds)
    private fun getCurrentEpisodeIndex() = host.currentEpisodeIndex()
    private fun changeEpisode(previous: Boolean, autoPlay: Boolean) = host.changeEpisode(previous, autoPlay)

    private val skipIntroPrefs: SkipIntroPreferences = Injekt.get()

    /** The parts the source or AniSkip marked; those have a skip button of their own. */
    private var stampedKinds: Set<SkipKind> = emptySet()
    /** Whether the player has reported the chapter since the marks were last added. */
    var chapterHandled = false
    private val autoSkipped = mutableSetOf<SkipKind>()

    fun onTimestamps(timestamps: List<TimeStamp>) {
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
    }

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
        _introTimes.value = anime?.takeIf { standalone.value == null }?.let { skipIntroPrefs.get(it.id) } ?: IntroTimes()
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
        val private = incognitoMode || standalone.value?.let { it.resumeKey == null } == true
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

    fun checkUpNext(position: Int, duration: Int, episode: Episode) {
        val next = nextEpisodeName()
        if (next == null || host.sleepArmed || !playerPreferences.upNextCard().get()) {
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
        if (standalone.value != null) null else currentPlaylist.value.getOrNull(getCurrentEpisodeIndex() + 1)?.name

    fun playUpNext() {
        playUpNext(currentEpisode.value ?: return, autoPlay = false)
    }

    private fun playUpNext(episode: Episode, autoPlay: Boolean) {
        upNext.play()
        _upNextCard.value = null
        // Only the credits were left, so the episode counts as watched whatever its share of the length is.
        host.completeEpisode(episode)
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

    fun checkManualSkip(position: Int) {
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
}
