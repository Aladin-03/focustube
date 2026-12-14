package dev.aladins.focustube.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.network.NetworkMonitor
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.Chapter
import dev.aladins.focustube.domain.model.SummaryStep
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.FeedbackRepository
import dev.aladins.focustube.domain.repository.HistoryRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.repository.VideoRepository
import dev.aladins.focustube.domain.repository.WatchLaterRepository
import dev.aladins.focustube.domain.usecase.MarkCompleteUseCase
import dev.aladins.focustube.domain.usecase.MarkWatchedUseCase
import dev.aladins.focustube.domain.usecase.ParseChaptersUseCase
import dev.aladins.focustube.domain.usecase.SetThumbUseCase
import dev.aladins.focustube.domain.usecase.SummarizeVideoUseCase
import dev.aladins.focustube.domain.usecase.UndoCompleteUseCase
import dev.aladins.focustube.navigation.Route
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Player (14, 15). Details come from the saved video (0 units); only an unsaved video costs one
 * videos.list call.
 *
 * Watch progress goes to History through [MarkWatchedUseCase], without a write every second: only
 * after about 10 s of play, then every 15 s, when paused, the moment it counts as watched, when it
 * ends, and when the screen goes away. Writes run in the app scope so leaving never loses one.
 * A video not yet watched resumes where the persona stopped. v1.1: the Chapters card (from the
 * description, 0 units) and Summarize (one OpenAI call, saved per video).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val videos: VideoRepository,
    private val personas: PersonaRepository,
    private val watchLater: WatchLaterRepository,
    private val history: HistoryRepository,
    private val markWatched: MarkWatchedUseCase,
    private val markComplete: MarkCompleteUseCase,
    private val undoComplete: UndoCompleteUseCase,
    private val feedback: FeedbackRepository,
    private val setThumb: SetThumbUseCase,
    private val settings: SettingsRepository,
    private val parseChapters: ParseChaptersUseCase,
    private val summarize: SummarizeVideoUseCase,
    @ApplicationScope private val appScope: CoroutineScope,
    network: NetworkMonitor
) : ViewModel() {
    private val videoId: String = checkNotNull(savedStateHandle.get<String>(Route.Player.VIDEO_ID_KEY))
    private val playback = MutableStateFlow(PlayerUiState(videoId))

    private var personaId: Long? = null
    private var hadHistory = false
    private var playedSeconds = 0f
    private var lastReported = -1f
    private var lastSavedAt = -SAVE_EVERY_SECONDS
    private var savedAsWatched = false

    /** The current persona's marks on this video: Watch later, completed, thumb. */
    private data class Marks(val saved: Boolean = false, val completed: Boolean = false, val thumb: Thumb? = null)

    private val marks =
        personas.observeCurrent().filterNotNull().flatMapLatest {
            combine(watchLater.observeIds(it.id), history.observeCompletedIds(it.id), feedback.observe(it.id)) {
                    saved,
                    done,
                    thumbs
                ->
                Marks(videoId in saved, videoId in done, thumbs[videoId])
            }
        }

    /** The chapters (read once per description, not on every progress tick) and the card's collapsed state. */
    private val chapters =
        combine(
            videos.observe(videoId)
                .map { video -> video?.let { parseChapters(it.description, it.durationSeconds) }.orEmpty() }
                .distinctUntilChanged(),
            settings.observeChaptersCollapsed()
        ) { list, collapsed -> list to collapsed }

    val uiState: StateFlow<PlayerUiState> =
        combine(
            playback,
            videos.observe(videoId),
            personas.observeCurrent(),
            marks.onStart { emit(Marks()) },
            chapters.onStart { emit(emptyList<Chapter>() to false) }
        ) { state, video, persona, m, (chapterList, collapsed) ->
            state.copy(
                chapters = chapterList,
                chaptersCollapsed = collapsed,
                video = video,
                personaName = persona?.name,
                isLoading = state.isLoading,
                isInWatchLater = m.saved,
                isCompleted = m.completed,
                canRate = persona?.hasGoal == true,
                thumb = m.thumb
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), PlayerUiState(videoId))

    init {
        // Offline the embedded player stays black: say why, and load it again once back online.
        viewModelScope.launch {
            network.isOnline.collect { online ->
                playback.update {
                    when {
                        !online -> it.copy(isOffline = true)
                        it.isOffline -> it.copy(isOffline = false, playerKey = it.playerKey + 1)
                        else -> it
                    }
                }
            }
        }
        viewModelScope.launch {
            val fetch = videos.fetchIfMissing(videoId)
            val persona = personas.observeCurrent().first()
            personaId = persona?.id
            val saved = persona?.let { history.getProgress(it.id, videoId) }
            hadHistory = saved != null
            savedAsWatched = saved?.isWatched == true
            val resumeAt =
                if (saved != null && !saved.isWatched &&
                    saved.positionSeconds < saved.durationSeconds - RESUME_TAIL_SECONDS
                ) {
                    saved.positionSeconds.toFloat()
                } else {
                    0f
                }
            playback.update {
                it.copy(isLoading = false, error = (fetch as? AppResult.Failure)?.error, positionSeconds = resumeAt)
            }
            lastReported = resumeAt
            lastSavedAt = resumeAt
        }
    }

    /** Called several times a second while playing. */
    fun onProgress(seconds: Float) {
        val delta = seconds - lastReported
        if (lastReported >= 0 && delta > 0 && delta <= MAX_TICK_SECONDS) playedSeconds += delta
        lastReported = seconds
        playback.update { it.copy(positionSeconds = seconds) }

        val video = currentVideo() ?: return
        if (!inHistory()) return
        val crossesIntoWatched =
            !savedAsWatched &&
                MarkWatchedUseCase.isWatched(seconds.toLong(), video.durationSeconds, video.isShort, ended = false)
        if (crossesIntoWatched || abs(seconds - lastSavedAt) >= SAVE_EVERY_SECONDS) save(video, seconds, ended = false)
    }

    fun onPaused() {
        // After the end, the full-length save stands; a later pause/leave mustn't overwrite it.
        if (playback.value.hasEnded) return
        val video = currentVideo() ?: return
        if (inHistory()) save(video, playback.value.positionSeconds, ended = false)
    }

    fun onEnded() {
        playback.update { it.copy(hasEnded = true) }
        val video = currentVideo() ?: return
        save(video, video.durationSeconds.toFloat(), ended = true)
    }

    /** The screen is going away (or the app to the background): save where we are. */
    fun onLeave() = onPaused()

    fun onReplay() {
        lastReported = 0f
        playback.update { it.copy(hasEnded = false, positionSeconds = 0f) }
    }

    fun onUnplayable() = playback.update { it.copy(isUnplayable = true) }

    fun onToggleWatchLater() {
        val id = personaId ?: return
        val saved = uiState.value.isInWatchLater
        viewModelScope.launch { if (saved) watchLater.remove(id, videoId) else watchLater.add(id, videoId) }
    }

    /** Marks the video complete for this persona, or undoes that (watched stays watched). */
    fun onToggleComplete() {
        val id = personaId ?: return
        val video = currentVideo() ?: return
        val completed = uiState.value.isCompleted
        appScope.launch { if (completed) undoComplete(id, videoId) else markComplete(id, video) }
    }

    /** Thumbs up ("Helpful") or down ("Not for my goal"): the same feedback as on picks. Tapping the given one takes it back. */
    fun onThumb(thumb: Thumb) {
        val id = personaId ?: return
        val video = currentVideo() ?: return
        appScope.launch { setThumb(id, video, thumb) }
    }

    /** A chapter was tapped: playback jumps to [seconds] (a seek, so it doesn't count as play). */
    fun onSeek(seconds: Float) {
        lastReported = seconds
        playback.update { it.copy(positionSeconds = seconds, hasEnded = false) }
    }

    fun onToggleChapters() {
        val collapsed = uiState.value.chaptersCollapsed
        viewModelScope.launch { settings.setChaptersCollapsed(!collapsed) }
    }

    /**
     * Opens the summary sheet. Summarize starts unless it is done or already running (so a second
     * open is instant); after a failure (or a key added since) it runs again.
     */
    fun onSummarize() {
        val video = currentVideo() ?: return
        playback.update { it.copy(isSummaryOpen = true) }
        when (playback.value.summary) {
            is SummaryState.Ready, is SummaryState.Working -> return
            is SummaryState.Failed, null -> Unit
        }
        playback.update { it.copy(summary = SummaryState.Working(SummaryStep.ReadingVideo)) }
        viewModelScope.launch {
            val result =
                summarize(video) { step ->
                    playback.update { state ->
                        val working = state.summary as? SummaryState.Working ?: return@update state
                        val paused = working.captionsPaused || step == SummaryStep.CaptionsPaused
                        state.copy(summary = SummaryState.Working(step, paused))
                    }
                }
            val done =
                when (result) {
                    is AppResult.Success -> SummaryState.Ready(result.value)
                    is AppResult.Failure -> SummaryState.Failed(result.error)
                }
            playback.update { it.copy(summary = done) }
        }
    }

    fun onDismissSummary() = playback.update { it.copy(isSummaryOpen = false) }

    /** In History once it has played ~10 s, or if it was already there. */
    private fun inHistory(): Boolean = hadHistory || playedSeconds >= ENTER_HISTORY_SECONDS

    private fun currentVideo(): Video? = uiState.value.video ?: playback.value.video

    private fun save(video: Video, position: Float, ended: Boolean) {
        val id = personaId ?: return
        hadHistory = true
        lastSavedAt = position
        if (ended ||
            MarkWatchedUseCase.isWatched(position.toLong(), video.durationSeconds, video.isShort, ended)
        ) {
            savedAsWatched =
                true
        }
        appScope.launch {
            markWatched(id, videoId, position.toLong(), video.durationSeconds, video.isShort, ended)
        }
    }

    internal companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val ENTER_HISTORY_SECONDS = 10f
        const val SAVE_EVERY_SECONDS = 15f
        const val RESUME_TAIL_SECONDS = 10L

        /** Bigger jumps are seeks, not playback. */
        const val MAX_TICK_SECONDS = 2f
    }
}
