package dev.aladins.focustube.feature.channels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Channel
import dev.aladins.focustube.domain.model.QuotaStatus
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.usecase.FollowChannelUseCase
import dev.aladins.focustube.domain.usecase.LibraryMarks
import dev.aladins.focustube.domain.usecase.MarkCompleteUseCase
import dev.aladins.focustube.domain.usecase.ObserveLibraryMarksUseCase
import dev.aladins.focustube.domain.usecase.ToggleWatchLaterUseCase
import dev.aladins.focustube.domain.usecase.UndoCompleteUseCase
import dev.aladins.focustube.navigation.Route
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How the channel page orders its uploads. ("Best for your goal" comes in v1.1.) */
enum class UploadSort { Newest, Popular }

/** Everything the channel page (10) shows. */
data class ChannelUiState(
    val channel: Channel? = null,
    val uploads: List<Video> = emptyList(),
    val sort: UploadSort = UploadSort.Newest,
    /** The current persona's name ("Remove from Guitar" / "Add to Guitar"). */
    val personaName: String = "",
    /** Whether the current persona has this channel. */
    val isFollowed: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: AppError? = null,
    val quota: QuotaStatus? = null,
    val marks: LibraryMarks = LibraryMarks(),
    /** Set right after "Remove from [persona]", so Undo can add it back with its original date. */
    val undo: UnfollowUndo? = null
) {
    val isLimitReached: Boolean get() = quota?.isExhausted == true || error == AppError.QuotaExceeded

    val canLoadMore: Boolean get() = channel?.hasMoreUploads == true && !isLoadingMore && !isLimitReached
}

/**
 * Channel page (10): header, "Remove from / Add to [persona]" (the current persona only), uploads
 * with Mark complete (completed ones stay, tagged)
 * (Newest, or Popular = loaded uploads by views, 0 units), "More uploads" (2 units per 50).
 * Opening a channel nobody follows saves its details and first uploads (3 units).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChannelViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val channels: ChannelRepository,
    private val personas: PersonaRepository,
    private val followChannel: FollowChannelUseCase,
    quota: QuotaRepository,
    observeMarks: ObserveLibraryMarksUseCase,
    private val toggleWatchLater: ToggleWatchLaterUseCase,
    private val markComplete: MarkCompleteUseCase,
    private val undoComplete: UndoCompleteUseCase
) : ViewModel() {
    private val channelId: String = checkNotNull(savedStateHandle.get<String>(Route.Channel.CHANNEL_ID_KEY))
    private val local = MutableStateFlow(ChannelUiState())

    private val current = personas.observeCurrent().filterNotNull()

    /** The current persona with whether it follows this channel, and its Library marks. */
    private val personaState =
        current.flatMapLatest { persona ->
            combine(
                channels.observeIsFollowed(persona.id, channelId),
                observeMarks(persona.id).onStart { emit(LibraryMarks()) }
            ) { followed, marks -> Triple(persona.name, followed, marks) }
        }.onStart { emit(Triple("", false, LibraryMarks())) }

    val uiState: StateFlow<ChannelUiState> =
        combine(
            combine(channels.observe(channelId), channels.observeUploads(channelId), ::Pair),
            personaState,
            quota.observeToday().onStart<QuotaStatus?> { emit(null) },
            local
        ) { (channel, uploads), (name, followed, m), q, l ->
            l.copy(
                channel = channel,
                uploads = if (l.sort ==
                    UploadSort.Popular
                ) {
                    uploads.sortedByDescending { it.viewCount ?: -1 }
                } else {
                    uploads
                },
                personaName = name,
                isFollowed = followed,
                isLoading = l.isLoading && channel == null,
                marks = m,
                quota = q
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChannelUiState())

    init {
        viewModelScope.launch {
            val result = channels.ensureChannel(channelId)
            local.update { it.copy(isLoading = false, error = (result as? AppResult.Failure)?.error) }
        }
    }

    fun onSort(sort: UploadSort) = local.update { it.copy(sort = sort) }

    fun onLoadMore() {
        if (!uiState.value.canLoadMore) return
        local.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            val result = channels.loadMoreUploads(channelId)
            local.update { it.copy(isLoadingMore = false, error = (result as? AppResult.Failure)?.error) }
        }
    }

    /** Adds this channel to the current persona. */
    fun onFollow() {
        viewModelScope.launch {
            val result = followChannel(current.first().id, channelId)
            local.update { it.copy(error = (result as? AppResult.Failure)?.error) }
        }
    }

    /** Removes this channel from the current persona only (Undo puts it back). */
    fun onUnfollow() {
        val channel = uiState.value.channel ?: return
        viewModelScope.launch {
            val id = current.first().id
            val since = channels.followedSince(id, channelId) ?: return@launch
            channels.unfollow(id, channelId)
            local.update { it.copy(undo = UnfollowUndo(channel, since)) }
        }
    }

    fun onUndo() {
        val last = local.value.undo ?: return
        local.update { it.copy(undo = null) }
        viewModelScope.launch { channels.restoreFollow(current.first().id, channelId, last.addedAt) }
    }

    fun onUndoDismissed() = local.update { it.copy(undo = null) }

    /** Marks a video complete for the current persona, or undoes that. It stays listed here, tagged. */
    fun onToggleComplete(video: Video) {
        viewModelScope.launch {
            val id = current.first().id
            if (video.id in uiState.value.marks.completedIds) undoComplete(id, video.id) else markComplete(id, video)
        }
    }

    fun onToggleWatchLater(videoId: String) {
        viewModelScope.launch { toggleWatchLater(current.first().id, videoId) }
    }
}
