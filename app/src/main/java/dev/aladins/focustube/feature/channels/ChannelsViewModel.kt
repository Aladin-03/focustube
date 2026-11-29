package dev.aladins.focustube.feature.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Channel
import dev.aladins.focustube.domain.model.FeedSectionContent
import dev.aladins.focustube.domain.model.FeedVideo
import dev.aladins.focustube.domain.model.QuotaStatus
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.HistoryRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.usecase.BuildChannelFeedUseCase
import dev.aladins.focustube.domain.usecase.CheckUploadsUseCase
import dev.aladins.focustube.domain.usecase.GroupByAgeUseCase
import dev.aladins.focustube.domain.usecase.LibraryMarks
import dev.aladins.focustube.domain.usecase.MarkCompleteUseCase
import dev.aladins.focustube.domain.usecase.ObserveLibraryMarksUseCase
import dev.aladins.focustube.domain.usecase.ToggleWatchLaterUseCase
import dev.aladins.focustube.domain.usecase.UndoCompleteUseCase
import java.time.ZoneId
import javax.inject.Inject
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.toJavaInstant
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

/**
 * My channels (08): the persona's Feed (date sections, without watched or completed videos;
 * sections collapse and stay collapsed per persona) and its channels. "Check now"
 * checks this persona's channels (1 unit each, plus 1 per 50 new videos). Removing a channel from
 * the persona can be undone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChannelsViewModel @Inject constructor(
    private val personas: PersonaRepository,
    private val channels: ChannelRepository,
    quota: QuotaRepository,
    observeMarks: ObserveLibraryMarksUseCase,
    private val toggleWatchLater: ToggleWatchLaterUseCase,
    history: HistoryRepository,
    private val markComplete: MarkCompleteUseCase,
    private val undoComplete: UndoCompleteUseCase,
    private val checkUploads: CheckUploadsUseCase,
    private val settings: SettingsRepository,
    buildFeed: BuildChannelFeedUseCase,
    private val clock: Clock,
    zone: ZoneId
) : ViewModel() {
    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<ChannelsUiState> =
        personas.observeCurrent().filterNotNull().flatMapLatest { persona ->
            combine(
                combine(
                    combine(
                        channels.observeFeed(persona.id, clock.now() - FEED_WINDOW),
                        history.observeHiddenIds(persona.id),
                        settings.observeCollapsedSections(persona.id)
                    ) { uploads, hidden, collapsed ->
                        buildFeed(uploads.map(::FeedVideo), hidden, collapsed, today(zone), zone)
                    },
                    channels.observeFollowed(persona.id),
                    channels.observeLastChecked(persona.id),
                    ::Triple
                ),
                observeMarks(persona.id).onStart { emit(LibraryMarks()) },
                quota.observeToday().onStart<QuotaStatus?> { emit(null) },
                local
            ) { (feed, followed, lastChecked), marks, q, l ->
                ChannelsUiState(
                    isLoading = false,
                    personaName = persona.name,
                    tab = l.tab,
                    feed = feed,
                    channels = followed,
                    lastCheckedAt = lastChecked,
                    isChecking = l.isChecking,
                    error = l.error,
                    quota = q,
                    marks = marks,
                    undo = l.undo,
                    completeUndo = l.completeUndo,
                    today = today(zone)
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ChannelsUiState())

    private fun today(zone: ZoneId) = clock.now().toJavaInstant().atZone(zone).toLocalDate()

    fun onTabChange(tab: ChannelsTab) = local.update { it.copy(tab = tab) }

    /** Collapses or expands a feed section; remembered for this persona across restarts. */
    fun onToggleSection(section: FeedSectionContent) = withPersona { id ->
        settings.setSectionCollapsed(id, section.section, collapsed = !section.isCollapsed)
    }

    /** Checks this persona's channels now. */
    fun onCheckNow() {
        if (local.value.isChecking) return
        local.update { it.copy(isChecking = true, error = null) }
        withPersona { id ->
            val result = checkUploads(personaId = id, force = true)
            local.update { it.copy(isChecking = false, error = (result as? AppResult.Failure)?.error) }
        }
    }

    fun onToggleWatchLater(videoId: String) = withPersona { id -> toggleWatchLater(id, videoId) }

    /** Removes the channel from this persona only (other personas keep it). */
    fun onUnfollow(channel: Channel) = withPersona { id ->
        val since = channels.followedSince(id, channel.id) ?: return@withPersona
        channels.unfollow(id, channel.id)
        local.update { it.copy(undo = UnfollowUndo(channel, since)) }
    }

    fun onUndo() {
        val last = local.value.undo ?: return
        local.update { it.copy(undo = null) }
        withPersona { id -> channels.restoreFollow(id, last.channel.id, last.addedAt) }
    }

    fun onUndoDismissed() = local.update { it.copy(undo = null) }

    /** Marks a feed video complete: it leaves the feed at once (Undo brings it back). */
    fun onMarkComplete(video: Video) = withPersona { id ->
        markComplete(id, video)
        local.update { it.copy(completeUndo = video) }
    }

    fun onUndoComplete() {
        val video = local.value.completeUndo ?: return
        local.update { it.copy(completeUndo = null) }
        withPersona { id -> undoComplete(id, video.id) }
    }

    fun onCompleteUndoDismissed() = local.update { it.copy(completeUndo = null) }

    private fun withPersona(block: suspend (Long) -> Unit) {
        viewModelScope.launch {
            val persona = personas.observeCurrent().first() ?: return@launch
            block(persona.id)
        }
    }

    private data class Local(
        val tab: ChannelsTab = ChannelsTab.Feed,
        val isChecking: Boolean = false,
        val error: AppError? = null,
        val undo: UnfollowUndo? = null,
        val completeUndo: Video? = null
    )

    internal companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** The feed reads uploads this far back; Last 6 months then cuts at 182 calendar days. */
        val FEED_WINDOW = (GroupByAgeUseCase.MAX_AGE_DAYS + 1).days
    }
}
