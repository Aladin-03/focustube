package dev.aladins.focustube.feature.picks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.HiddenSet
import dev.aladins.focustube.domain.model.LanguageView
import dev.aladins.focustube.domain.model.Persona
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.PickBatch
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.FeedbackRepository
import dev.aladins.focustube.domain.repository.HiddenChannelRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.PicksRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.repository.WatchLaterRepository
import dev.aladins.focustube.domain.usecase.BuildPicksListUseCase
import dev.aladins.focustube.domain.usecase.FollowChannelUseCase
import dev.aladins.focustube.domain.usecase.ObserveHiddenForPersonaUseCase
import dev.aladins.focustube.domain.usecase.PicksRefreshState
import dev.aladins.focustube.domain.usecase.RefreshPicksUseCase
import dev.aladins.focustube.domain.usecase.SetThumbUseCase
import dev.aladins.focustube.domain.usecase.ToggleWatchLaterUseCase
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Picks tab for the current persona. Everything shown comes from the saved batch: reopening the
 * tab or restarting the app costs nothing. Only Find picks, Refresh, Try again and applying a
 * different region choice (or, v1.1, a content-language choice with no saved batch) start a Refresh (about 408 units and 2 OpenAI calls). Watched,
 * completed, thumbed-down and hidden-channel picks drop out the moment that happens.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PicksViewModel @Inject constructor(
    private val personas: PersonaRepository,
    settings: SettingsRepository,
    quota: QuotaRepository,
    private val picks: PicksRepository,
    private val feedback: FeedbackRepository,
    private val hiddenChannels: HiddenChannelRepository,
    channels: ChannelRepository,
    watchLater: WatchLaterRepository,
    observeHidden: ObserveHiddenForPersonaUseCase,
    private val buildList: BuildPicksListUseCase,
    private val refresh: RefreshPicksUseCase,
    private val setThumb: SetThumbUseCase,
    private val toggleWatchLater: ToggleWatchLaterUseCase,
    private val followChannel: FollowChannelUseCase
) : ViewModel() {
    private val local = MutableStateFlow(Local())

    private val persona = personas.observeCurrent().filterNotNull()

    /**
     * The newest batch for the persona's content languages, how many pages are open, and what is
     * hidden: the cards on screen.
     */
    private data class BatchView(
        val batch: PickBatch?,
        val pagesShown: Int,
        val hidden: HiddenSet,
        val languages: ContentLanguages
    )

    private val batchView: Flow<BatchView> = persona.flatMapLatest { p ->
        personas.observeLanguages(p.id, LanguageView.Picks).flatMapLatest { languages ->
            combine(
                picks.observeLatest(p.id, languages),
                observeHidden(p.id),
                ::Pair
            ).flatMapLatest { (batch, hidden) ->
                if (batch == null) {
                    flowOf(BatchView(null, 1, hidden, languages))
                } else {
                    picks.observePagesShown(p.id, batch.id).map { BatchView(batch, it, hidden, languages) }
                }
            }
        }
    }

    /** The persona's marks on cards: Watch later, thumbs, followed channels. */
    private data class Marks(val watchLater: Set<String>, val thumbs: Map<String, Thumb>, val followed: Set<String>)

    private val marks: Flow<Marks> = persona.flatMapLatest { p ->
        combine(watchLater.observeIds(p.id), feedback.observe(p.id), channels.observeFollowedIds(p.id), ::Marks)
    }.onStart { emit(Marks(emptySet(), emptyMap(), emptySet())) }

    private val refreshState: Flow<PicksRefreshState> = persona.flatMapLatest { refresh.observe(it.id) }

    val uiState: StateFlow<PicksUiState> =
        combine(
            combine(persona, settings.observeMissingKeys(NEEDED_KEYS), settings.observeDefaultRegions(), ::Triple),
            batchView,
            combine(
                refreshState,
                quota.observeToday().map { it.isExhausted }.onStart { emit(false) },
                persona.flatMapLatest { picks.observeView(it.id) }.onStart { emit(null) },
                ::Triple
            ),
            marks,
            local
        ) { (p, missing, defaults), view, (run, exhausted, savedView), m, l ->
            val shown = PicksView.entries.firstOrNull { it.name == savedView } ?: PicksView.ForYou
            state(p, missing, defaults, view, run, exhausted, m, l).copy(view = shown)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), PicksUiState())

    @Suppress("LongParameterList")
    private fun state(
        p: Persona,
        missing: List<ApiKey>,
        defaults: List<Region>,
        view: BatchView,
        run: PicksRefreshState,
        exhausted: Boolean,
        m: Marks,
        l: Local
    ): PicksUiState {
        val list = view.batch?.let { buildList(it, view.hidden, view.pagesShown) }
        val goalHash = p.goal?.takeIf { it.isNotBlank() }?.let(picks::goalHash)
        return PicksUiState(
            isLoading = false,
            personaId = p.id,
            goal = p.goal,
            missingKeys = missing,
            regions = p.regions,
            languages = view.languages,
            defaultRegions = defaults,
            hasBatch = view.batch != null,
            savedAt = view.batch?.createdAt,
            picks = list?.picks.orEmpty(),
            hasMore = list?.hasMore == true,
            isBatchUsedUp = list?.isBatchUsedUp == true,
            isGoalChanged = view.batch != null && goalHash != null && view.batch.goalHash != goalHash,
            isRefreshing = run.isRunning,
            progress = run.progress,
            isShowingMore = run.isShowMore,
            error = run.error?.takeIf { it != AppError.QuotaExceeded },
            isLimitReached = exhausted || run.error == AppError.QuotaExceeded,
            watchLaterIds = m.watchLater,
            thumbs = m.thumbs,
            followedChannelIds = m.followed,
            undo = l.undo
        )
    }

    /** Switches For you / Roadmap; remembered per persona. */
    fun onViewChange(view: PicksView) {
        viewModelScope.launch { picks.setView(persona.first().id, view.name) }
    }

    /** Find picks, Refresh and Try again: one Refresh in the background (ignored while one runs). */
    fun onRefresh() {
        val state = uiState.value
        if (!state.canRefresh || !state.hasGoal) return
        refresh.launch(state.personaId)
    }

    /**
     * "Show more": the next page of the saved batch, judged by its content first (0 units, about 2
     * OpenAI calls), in the background under the same per-persona lock as Refresh.
     */
    fun onShowMore() {
        if (uiState.value.isRefreshing) return
        viewModelScope.launch {
            val batch = batchView.first().batch ?: return@launch
            refresh.launchShowMore(persona.first().id, batch.id)
        }
    }

    /** Thumbs up: stays on the card as a filled icon; tapping again takes it back. */
    fun onThumbUp(pick: Pick) {
        viewModelScope.launch { setThumb(persona.first().id, pick.video, Thumb.Up) }
    }

    /** Thumbs down (or "Not for my goal"): the pick leaves at once; Undo puts it back. */
    fun onThumbDown(pick: Pick) {
        viewModelScope.launch {
            val before = setThumb(persona.first().id, pick.video, Thumb.Down)
            if (before != Thumb.Down) local.update { it.copy(undo = PickUndo.ThumbDown(pick.video, before)) }
        }
    }

    /** "Never show [channel]": its picks leave at once; Undo shows them again. */
    fun onNeverShowChannel(pick: Pick) {
        viewModelScope.launch {
            hiddenChannels.hide(persona.first().id, pick.video.channelId)
            local.update { it.copy(undo = PickUndo.HiddenChannel(pick.video.channelId, pick.video.channelTitle)) }
        }
    }

    fun onToggleWatchLater(pick: Pick) {
        viewModelScope.launch { toggleWatchLater(persona.first().id, pick.video.id) }
    }

    /** "Add [channel] to My channels" (its older uploads then load in the background, about 12 units). */
    fun onAddChannel(pick: Pick) {
        viewModelScope.launch { followChannel(persona.first().id, pick.video.channelId) }
    }

    fun onUndo() {
        val undo = local.value.undo ?: return
        local.update { it.copy(undo = null) }
        viewModelScope.launch {
            val id = persona.first().id
            when (undo) {
                is PickUndo.ThumbDown -> setThumb.undo(id, undo.video, undo.before)
                is PickUndo.HiddenChannel -> hiddenChannels.unhide(id, undo.channelId)
            }
        }
    }

    fun onUndoDismissed() = local.update { it.copy(undo = null) }

    /** Saves the persona's regions; a different choice starts a Refresh with them. */
    fun onRegionsApply(regions: List<Region>) {
        if (regions.isEmpty()) return
        viewModelScope.launch {
            val p = persona.first()
            if (regions == p.regions) return@launch
            personas.setRegions(p.id, regions)
            refresh.launch(p.id)
        }
    }

    /**
     * Saves the persona's content languages for For you (v1.1). A choice with a saved batch shows
     * it (0 units); otherwise a Refresh starts with it.
     */
    fun onLanguagesApply(languages: ContentLanguages) {
        viewModelScope.launch {
            val p = persona.first()
            if (languages == personas.observeLanguages(p.id, LanguageView.Picks).first()) return@launch
            personas.setLanguages(p.id, LanguageView.Picks, languages)
            val state = uiState.value
            if (picks.observeLatest(p.id, languages).first() == null && state.canRefresh && state.hasGoal) {
                refresh.launch(p.id)
            }
        }
    }

    private data class Local(val undo: PickUndo? = null)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** For you and Roadmap find videos on YouTube and choose them with OpenAI. */
        val NEEDED_KEYS = setOf(ApiKey.YouTube, ApiKey.OpenAi)
    }
}
