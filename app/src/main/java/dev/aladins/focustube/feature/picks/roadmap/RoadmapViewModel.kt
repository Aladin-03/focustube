package dev.aladins.focustube.feature.picks.roadmap

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.HideRule
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.Roadmap
import dev.aladins.focustube.domain.model.RoadmapStage
import dev.aladins.focustube.domain.model.StageName
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.HiddenChannelRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.RoadmapRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.usecase.BuildRoadmapUseCase
import dev.aladins.focustube.domain.usecase.DeleteRoadmapUseCase
import dev.aladins.focustube.domain.usecase.FollowChannelUseCase
import dev.aladins.focustube.domain.usecase.LibraryMarks
import dev.aladins.focustube.domain.usecase.MarkCompleteUseCase
import dev.aladins.focustube.domain.usecase.ObserveHiddenForPersonaUseCase
import dev.aladins.focustube.domain.usecase.ObserveLibraryMarksUseCase
import dev.aladins.focustube.domain.usecase.SetThumbUseCase
import dev.aladins.focustube.domain.usecase.ToggleWatchLaterUseCase
import dev.aladins.focustube.domain.usecase.UndoCompleteUseCase
import dev.aladins.focustube.navigation.Route
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A saved roadmap (screen 21). [stages] show only the videos not hidden (thumbs down, hidden channels). */
data class RoadmapUiState(
    val isLoading: Boolean = true,
    /** Deleted (or gone): the screen closes. */
    val isGone: Boolean = false,
    val roadmap: Roadmap? = null,
    val stages: List<RoadmapStage> = emptyList(),
    val collapsed: Set<StageName> = emptySet(),
    val marks: LibraryMarks = LibraryMarks(),
    val followedChannelIds: Set<String> = emptySet(),
    val defaultRegions: List<Region> = Region.Defaults,
    val progress: BuildProgress? = null,
    val error: AppError? = null,
    val isLimitReached: Boolean = false,
    val hasKey: Boolean = true,
    val undo: PickUndo? = null,
    /** Opened because its topic was built again with other regions: say so once. */
    val showSameTopicNote: Boolean = false
) {
    val isBuilding: Boolean get() = progress != null
    val canRefresh: Boolean get() = hasKey && !isBuilding && !isLimitReached
}

/**
 * Screen 21. Everything comes from the saved roadmap (0 units). Refresh, or applying different
 * regions, rebuilds it in place (Done ticks kept by stage name). Watched and completed videos stay
 * with their tags; thumbs down and hidden channels leave at once (Undo).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RoadmapViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    personas: PersonaRepository,
    settings: SettingsRepository,
    quota: QuotaRepository,
    channels: ChannelRepository,
    private val roadmaps: RoadmapRepository,
    private val hiddenChannels: HiddenChannelRepository,
    observeHidden: ObserveHiddenForPersonaUseCase,
    observeMarks: ObserveLibraryMarksUseCase,
    private val build: BuildRoadmapUseCase,
    private val delete: DeleteRoadmapUseCase,
    private val setThumb: SetThumbUseCase,
    private val toggleWatchLater: ToggleWatchLaterUseCase,
    private val markComplete: MarkCompleteUseCase,
    private val undoComplete: UndoCompleteUseCase,
    private val followChannel: FollowChannelUseCase,
    @ApplicationScope private val appScope: CoroutineScope
) : ViewModel() {
    private val roadmapId: Long = checkNotNull(savedStateHandle.get<Long>(Route.Roadmap.ROADMAP_ID_KEY))
    private val local = MutableStateFlow(
        Local(
            sameTopicNote =
                savedStateHandle.get<Boolean>(Route.Roadmap.SAME_TOPIC_KEY) == true
        )
    )

    private data class Local(val undo: PickUndo? = null, val sameTopicNote: Boolean = false)

    private val roadmap = roadmaps.observe(roadmapId)

    val uiState: StateFlow<RoadmapUiState> =
        roadmap.flatMapLatest { r ->
            if (r == null) return@flatMapLatest flowOf(RoadmapUiState(isLoading = false, isGone = true))
            combine(
                combine(observeHidden(r.personaId), roadmaps.observeCollapsed(roadmapId), ::Pair),
                combine(observeMarks(r.personaId), channels.observeFollowedIds(r.personaId), ::Pair),
                combine(
                    build.observe(r.personaId),
                    quota.observeToday().map {
                        it.isExhausted
                    }.onStart { emit(false) },
                    ::Pair
                ),
                combine(
                    settings.observeMissingKeys(setOf(ApiKey.YouTube, ApiKey.OpenAi)).map { it.isEmpty() },
                    settings.observeDefaultRegions(),
                    ::Pair
                ),
                combine(local, delete.pending, ::Pair)
            ) { (hidden, collapsed), (marks, followed), (run, exhausted), (hasKey, defaults), (l, pending) ->
                val mine = run.roadmapId == roadmapId
                RoadmapUiState(
                    isLoading = false,
                    isGone = roadmapId in pending,
                    roadmap = r,
                    stages = r.stages.map { s ->
                        s.copy(videos = s.videos.filterNot { hidden.hides(it.video, HideRule.KeepProgress) })
                    },
                    collapsed = collapsed,
                    marks = marks,
                    followedChannelIds = followed,
                    defaultRegions = defaults,
                    progress = run.progress?.takeIf { mine },
                    error = run.error?.takeIf { mine && it != AppError.QuotaExceeded },
                    isLimitReached = exhausted || (mine && run.error == AppError.QuotaExceeded),
                    hasKey = hasKey,
                    undo = l.undo,
                    showSameTopicNote = l.sameTopicNote
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RoadmapUiState())

    private fun current(): Roadmap? = uiState.value.roadmap

    /** Rebuilds this roadmap with its regions (about 305 to 510 units, 2 OpenAI calls). */
    fun onRefresh() {
        val r = current() ?: return
        if (!uiState.value.canRefresh) return
        build.launch(r.personaId, r.topic, r.regions, roadmapId, r.languages)
    }

    /** Different regions rebuild this roadmap with them (they apply to it only). */
    fun onRegionsApply(regions: List<Region>) {
        val r = current() ?: return
        if (regions.isEmpty() || regions == r.regions || !uiState.value.canRefresh) return
        build.launch(r.personaId, r.topic, regions, roadmapId, r.languages)
    }

    /** v1.1: different content languages rebuild this roadmap with them (they apply to it only). */
    fun onLanguagesApply(languages: ContentLanguages) {
        val r = current() ?: return
        if (languages == r.languages || !uiState.value.canRefresh) return
        build.launch(r.personaId, r.topic, r.regions, roadmapId, languages)
    }

    fun onToggleStage(stage: RoadmapStage) {
        viewModelScope.launch { roadmaps.setCollapsed(roadmapId, stage.name, stage.name !in uiState.value.collapsed) }
    }

    /** Done collapses the stage; not done opens it again. */
    fun onToggleDone(stage: RoadmapStage) {
        viewModelScope.launch { roadmaps.setStageDone(roadmapId, stage.name, stage.position, !stage.isDone) }
    }

    fun onToggleWatchLater(video: Video) {
        val r = current() ?: return
        viewModelScope.launch { toggleWatchLater(r.personaId, video.id) }
    }

    /** Mark complete (the video stays, tagged) or undo it. */
    fun onToggleComplete(video: Video) {
        val r = current() ?: return
        val done = video.id in uiState.value.marks.completedIds
        appScope.launch { if (done) undoComplete(r.personaId, video.id) else markComplete(r.personaId, video) }
    }

    /** "Not for my goal": the video leaves its stage at once (Undo). */
    fun onThumbDown(video: Video) {
        val r = current() ?: return
        viewModelScope.launch {
            val before = setThumb(r.personaId, video, Thumb.Down)
            if (before != Thumb.Down) local.update { it.copy(undo = PickUndo.ThumbDown(video, before)) }
        }
    }

    fun onNeverShowChannel(video: Video) {
        val r = current() ?: return
        viewModelScope.launch {
            hiddenChannels.hide(r.personaId, video.channelId)
            local.update { it.copy(undo = PickUndo.HiddenChannel(video.channelId, video.channelTitle)) }
        }
    }

    fun onAddChannel(video: Video) {
        val r = current() ?: return
        viewModelScope.launch { followChannel(r.personaId, video.channelId) }
    }

    fun onUndo() {
        val r = current() ?: return
        val undo = local.value.undo ?: return
        local.update { it.copy(undo = null) }
        viewModelScope.launch {
            when (undo) {
                is PickUndo.ThumbDown -> setThumb.undo(r.personaId, undo.video, undo.before)
                is PickUndo.HiddenChannel -> hiddenChannels.unhide(r.personaId, undo.channelId)
            }
        }
    }

    fun onUndoDismissed() = local.update { it.copy(undo = null) }

    fun onSameTopicNoteShown() = local.update { it.copy(sameTopicNote = false) }

    /** "Delete roadmap": marked pending; the list offers Undo and deletes it for real. */
    fun onDelete() {
        val r = current() ?: return
        delete.request(r.personaId, roadmapId)
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
