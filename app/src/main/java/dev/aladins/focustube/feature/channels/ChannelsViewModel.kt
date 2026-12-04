package dev.aladins.focustube.feature.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Channel
import dev.aladins.focustube.domain.model.FeedSectionContent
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
import dev.aladins.focustube.domain.usecase.SyncChannelFeedUseCase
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
 * My channels (08): the persona's Feed and its channels. The feed is date sections, or New and
 * Best for your goal for a persona with a goal and an OpenAI key; watched and completed videos are
 * left out; sections collapse and stay collapsed per persona. Opening it fills in what is missing
 * (back catalogs, scores) once; Check now checks for new uploads and then does the same. "Check now"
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
    private val syncFeed: SyncChannelFeedUseCase,
    buildFeed: BuildChannelFeedUseCase,
    private val clock: Clock,
    zone: ZoneId
) : ViewModel() {
    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<ChannelsUiState> =
        combine(
            personas.observeCurrent().filterNotNull(),
            settings.observeHasKey(ApiKey.OpenAi),
            settings.observeMissingKeys(setOf(ApiKey.YouTube)),
            ::Triple
        ).flatMapLatest { (persona, hasKey, missing) ->
            val goalMode = persona.hasGoal && hasKey
            combine(
                combine(
                    combine(
                        channels.observeFeedCandidates(
                            personaId = persona.id,
                            goal = persona.goal,
                            since = clock.now() - if (goalMode) GOAL_NEW_WINDOW else FEED_WINDOW,
                            minScore = if (goalMode) BuildChannelFeedUseCase.BEST_MIN_SCORE else NO_SCORE
                        ),
                        history.observeHiddenIds(persona.id),
                        settings.observeCollapsedSections(persona.id),
                        local.map { it.bestLimit }.distinctUntilChanged()
                    ) { candidates, hidden, collapsed, bestLimit ->
                        buildFeed(candidates, hidden, collapsed, persona.hasGoal, hasKey, today(zone), zone, bestLimit)
                    },
                    channels.observeFollowed(persona.id),
                    channels.observeLastChecked(persona.id),
                    ::Triple
                ),
                combine(
                    observeMarks(persona.id).onStart { emit(LibraryMarks()) },
                    syncFeed.observe(persona.id),
                    ::Pair
                ),
                quota.observeToday().onStart<QuotaStatus?> { emit(null) },
                local
            ) { (feed, followed, lastChecked), (marks, sync), q, l ->
                ChannelsUiState(
                    isLoading = false,
                    missingKeys = missing,
                    personaName = persona.name,
                    tab = l.tab,
                    feed = feed,
                    channels = followed,
                    lastCheckedAt = lastChecked,
                    isChecking = l.isChecking,
                    syncStep = sync.step,
                    error = l.error ?: sync.error,
                    quota = q,
                    marks = marks,
                    undo = l.undo,
                    completeUndo = l.completeUndo,
                    today = today(zone)
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ChannelsUiState())

    private fun today(zone: ZoneId) = clock.now().toJavaInstant().atZone(zone).toLocalDate()

    /**
     * The feed opened: load what is missing (back catalogs of channels added before 5.1, scores
     * for uploads checked in the background). Costs nothing when everything is there.
     */
    fun onFeedShown() = withPersona { id -> syncFeed.runIfNeeded(id) }

    /** "Show more" under Best for your goal: 20 more. */
    fun onShowMoreBest() = local.update { it.copy(bestLimit = it.bestLimit + BuildChannelFeedUseCase.BEST_PAGE) }

    /** Leaving the feed: Best for your goal goes back to its first 20. */
    fun onFeedHidden() = local.update { it.copy(bestLimit = BuildChannelFeedUseCase.BEST_PAGE) }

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
            val checked = checkUploads(personaId = id, force = true)
            // Then fill in what's missing: back catalogs, and scores for the new uploads.
            val result = if (checked is AppResult.Success) syncFeed(id) else checked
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
        val completeUndo: Video? = null,
        val bestLimit: Int = BuildChannelFeedUseCase.BEST_PAGE
    )

    internal companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** The date feed reads uploads this far back; Last 6 months then cuts at 182 calendar days. */
        val FEED_WINDOW = (GroupByAgeUseCase.MAX_AGE_DAYS + 1).days

        /** The goal feed reads all uploads this recent (for New), plus older ones that scored well. */
        val GOAL_NEW_WINDOW = (BuildChannelFeedUseCase.NEW_MAX_DAYS + 1).days

        /** No score reaches this: the date feed doesn't add older scored uploads. */
        const val NO_SCORE = 101
    }
}
