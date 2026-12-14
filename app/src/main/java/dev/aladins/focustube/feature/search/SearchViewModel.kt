package dev.aladins.focustube.feature.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.network.NetworkMonitor
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.HiddenSet
import dev.aladins.focustube.domain.model.HideRule
import dev.aladins.focustube.domain.model.LanguageView
import dev.aladins.focustube.domain.model.Persona
import dev.aladins.focustube.domain.model.QuotaStatus
import dev.aladins.focustube.domain.model.RecentSearch
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.SavedSearch
import dev.aladins.focustube.domain.model.SearchKey
import dev.aladins.focustube.domain.model.SearchMode
import dev.aladins.focustube.domain.model.ShortsFilter
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.HiddenChannelRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.SearchRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.usecase.AiSearchState
import dev.aladins.focustube.domain.usecase.FollowChannelUseCase
import dev.aladins.focustube.domain.usecase.LibraryMarks
import dev.aladins.focustube.domain.usecase.MarkCompleteUseCase
import dev.aladins.focustube.domain.usecase.ObserveHiddenForPersonaUseCase
import dev.aladins.focustube.domain.usecase.ObserveLibraryMarksUseCase
import dev.aladins.focustube.domain.usecase.SearchAiUseCase
import dev.aladins.focustube.domain.usecase.SetThumbUseCase
import dev.aladins.focustube.domain.usecase.ToggleWatchLaterUseCase
import dev.aladins.focustube.domain.usecase.UndoCompleteUseCase
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
 * AI search (11) and Classic search (12) for the current persona, switched by the AI / Classic
 * toggle (remembered per persona). Saved results first: the same search again costs 0 units.
 * Classic: Refresh and "More results" call YouTube; filtering never does. AI: [SearchAiUseCase]
 * runs in the app scope; rows leave at once when hidden (Undo puts them back).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val personas: PersonaRepository,
    private val searches: SearchRepository,
    quota: QuotaRepository,
    private val settings: SettingsRepository,
    observeMarks: ObserveLibraryMarksUseCase,
    private val toggleWatchLater: ToggleWatchLaterUseCase,
    private val searchAi: SearchAiUseCase,
    observeHidden: ObserveHiddenForPersonaUseCase,
    channels: ChannelRepository,
    private val hiddenChannels: HiddenChannelRepository,
    private val setThumb: SetThumbUseCase,
    private val markComplete: MarkCompleteUseCase,
    private val undoComplete: UndoCompleteUseCase,
    private val followChannel: FollowChannelUseCase,
    @ApplicationScope private val appScope: CoroutineScope,
    networkMonitor: NetworkMonitor
) : ViewModel() {
    /** The search field's text. */
    val query = TextFieldState()

    /** The persona's Watch later ids and watch progress (bookmarks and progress bars on rows). */
    private val library =
        personas.observeCurrent().filterNotNull().flatMapLatest { observeMarks(it.id) }.onStart { emit(LibraryMarks()) }

    private val submitted = MutableStateFlow<SearchKey?>(null)
    private val filter = MutableStateFlow(ShortsFilter.All)
    private val request = MutableStateFlow(RequestState())
    private val local = MutableStateFlow(Local())

    private val persona = personas.observeCurrent().filterNotNull()

    private val hasOpenAiKey = settings.observeHasKey(ApiKey.OpenAi)

    /** Missing keys per mode: Classic needs YouTube, AI needs both. */
    private val missingClassic = settings.observeMissingKeys(setOf(ApiKey.YouTube))
    private val missingAi = settings.observeMissingKeys(setOf(ApiKey.YouTube, ApiKey.OpenAi))

    /** The mode used last, or at first AI for a persona with a goal and a key, otherwise Classic. */
    private val mode: Flow<SearchMode> =
        persona.flatMapLatest { p ->
            combine(searches.observeMode(p.id), hasOpenAiKey) { stored, key ->
                stored ?: if (!p.goal.isNullOrBlank() && key) SearchMode.Ai else SearchMode.Classic
            }
        }.distinctUntilChanged()

    /** v1.1: the content languages AI search uses, remembered per persona. */
    private val languages: Flow<ContentLanguages> =
        persona.flatMapLatest { personas.observeLanguages(it.id, LanguageView.Search) }.distinctUntilChanged()

    private val saved = submitted.flatMapLatest { key -> if (key == null) flowOf(null) else searches.observe(key) }

    private val recent =
        combine(persona, mode, languages, ::Triple).flatMapLatest { (p, m, langs) ->
            val regionsKey = p.regions.map { it.code }.sorted()
            // AI: only searches in the current content languages (a tap reopens them for free).
            val wanted = if (m == SearchMode.Ai) langs else ContentLanguages.ENGLISH
            searches.observeRecent(p.id, m).map { list ->
                list.filter { it.regions.map { r -> r.code }.sorted() == regionsKey && it.languages == wanted }
            }
        }

    /** The running AI search, what the persona hides now, and its channels. */
    private val ai =
        persona.flatMapLatest { p ->
            combine(searchAi.observe(p.id), observeHidden(p.id), channels.observeFollowedIds(p.id), ::AiExtras)
        }.onStart { emit(AiExtras()) }

    val uiState: StateFlow<SearchUiState> =
        combine(
            combine(
                persona,
                settings.observeDefaultRegions(),
                quota.observeToday().onStart<QuotaStatus?> {
                    emit(null)
                },
                ::Triple
            ),
            combine(submitted, saved, filter, ::Triple),
            combine(request, recent.onStart { emit(emptyList()) }, local, ::Triple),
            combine(library, mode, combine(missingClassic, missingAi, ::Pair), ::Triple),
            combine(ai, languages.onStart { emit(ContentLanguages.ENGLISH) }, ::Pair)
        ) { (p, defaults, q), (key, savedSearch, filterValue), (req, rec, l), (marks, m, missing), (extras, langs) ->
            val classic =
                buildState(
                    p,
                    defaults,
                    q,
                    key,
                    savedSearch,
                    filterValue,
                    req,
                    rec
                ).copy(marks = marks, languages = langs)
            if (m == SearchMode.Classic) {
                classic.copy(missingKeys = missing.first)
            } else {
                aiState(classic, key, savedSearch, extras, l).copy(mode = m, missingKeys = missing.second)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SearchUiState())

    init {
        // Back online after being offline: a network error from an AI search goes by itself.
        viewModelScope.launch {
            var wasOffline = false
            networkMonitor.isOnline.collect { online ->
                if (!online) {
                    wasOffline = true
                } else if (wasOffline) {
                    wasOffline = false
                    clearAiNetworkError()
                }
            }
        }
        // Clearing the field goes back to Recent.
        viewModelScope.launch {
            snapshotFlow { query.text.toString() }.collect { text ->
                if (text.isBlank()) {
                    submitted.value = null
                    request.value = RequestState()
                }
            }
        }
    }

    /** Searches for the field's text with the persona's regions (0 units if already saved). */
    fun onSearch() {
        viewModelScope.launch {
            val p = currentPersona() ?: return@launch
            search(p.id, p.regions, refresh = false)
        }
    }

    fun onRefresh() {
        val key = submitted.value ?: return
        if (key.mode == SearchMode.Ai) {
            if (uiState.value.canRefresh) searchAi.launch(key, refresh = true)
            return
        }
        run(isMore = false) { searches.search(key, refresh = true) }
    }

    /** AI search's Try again: a failed refresh asks again; a failed first search searches again. */
    fun onTryAgain() {
        val key = submitted.value ?: return
        if (key.mode == SearchMode.Ai) {
            searchAi.launch(key, refresh = uiState.value.saved != null)
        } else {
            onSearch()
        }
    }

    fun onLoadMore() {
        val key = submitted.value ?: return
        if (key.mode == SearchMode.Ai) return
        run(isMore = true) { searches.loadMore(key) }
    }

    /** Switches AI / Classic (remembered per persona); an open search runs again, cache first. */
    fun onModeChange(value: SearchMode) {
        viewModelScope.launch {
            val p = currentPersona() ?: return@launch
            searches.setMode(p.id, value)
            val key = submitted.value ?: return@launch
            search(p.id, key.regions, refresh = false, mode = value)
        }
    }

    /** Saves or removes a result from the persona's Watch later. */
    fun onToggleWatchLater(videoId: String) {
        viewModelScope.launch {
            val p = currentPersona() ?: return@launch
            toggleWatchLater(p.id, videoId)
        }
    }

    fun onFilterChange(value: ShortsFilter) {
        filter.value = value
    }

    /** Opens a saved search (0 units). */
    fun onRecentClick(recent: RecentSearch) {
        query.setTextAndPlaceCursorAtEnd(recent.query)
        viewModelScope.launch {
            val p = currentPersona() ?: return@launch
            search(p.id, recent.regions, refresh = false)
        }
    }

    fun onRecentRemove(recent: RecentSearch) {
        viewModelScope.launch {
            val p = currentPersona() ?: return@launch
            searches.remove(SearchKey(p.id, recent.query, currentMode(), recent.regions, recent.languages))
        }
    }

    /** Saves the persona's regions; an open search runs again with them. */
    fun onRegionsApply(regions: List<Region>) {
        if (regions.isEmpty()) return
        viewModelScope.launch {
            val p = currentPersona() ?: return@launch
            personas.setRegions(p.id, regions)
            if (submitted.value != null) search(p.id, regions, refresh = false)
        }
    }

    /** v1.1: saves the persona's content languages for AI search; an open AI search runs again with them. */
    fun onLanguagesApply(choice: ContentLanguages) {
        viewModelScope.launch {
            val p = currentPersona() ?: return@launch
            if (choice == languages.first()) return@launch
            personas.setLanguages(p.id, LanguageView.Search, choice)
            val open = submitted.value
            if (open != null && open.mode == SearchMode.Ai) search(p.id, open.regions, refresh = false)
        }
    }

    /** AI search: Mark complete (the row leaves, Undo) or undo it. */
    fun onToggleComplete(video: Video) {
        val done = video.id in uiState.value.marks.completedIds
        withPersona { id ->
            if (done) {
                undoComplete(id, video.id)
            } else {
                appScope.launch { markComplete(id, video) }
                local.update { it.copy(completeUndo = video) }
            }
        }
    }

    fun onUndoComplete() {
        val video = local.value.completeUndo ?: return
        local.update { it.copy(completeUndo = null) }
        withPersona { id -> undoComplete(id, video.id) }
    }

    fun onCompleteUndoDismissed() = local.update { it.copy(completeUndo = null) }

    /** "Not for my goal" (a thumbs down): the row leaves at once (Undo). */
    fun onThumbDown(video: Video) = withPersona { id ->
        val before = setThumb(id, video, Thumb.Down)
        if (before != Thumb.Down) local.update { it.copy(undo = PickUndo.ThumbDown(video, before)) }
    }

    /** "Never show [channel]": its rows leave at once (Undo). */
    fun onNeverShowChannel(video: Video) = withPersona { id ->
        hiddenChannels.hide(id, video.channelId)
        local.update { it.copy(undo = PickUndo.HiddenChannel(video.channelId, video.channelTitle)) }
    }

    fun onAddChannel(video: Video) = withPersona { id -> followChannel(id, video.channelId) }

    fun onUndo() {
        val undo = local.value.undo ?: return
        local.update { it.copy(undo = null) }
        withPersona { id ->
            when (undo) {
                is PickUndo.ThumbDown -> setThumb.undo(id, undo.video, undo.before)
                is PickUndo.HiddenChannel -> hiddenChannels.unhide(id, undo.channelId)
            }
        }
    }

    fun onUndoDismissed() = local.update { it.copy(undo = null) }

    private suspend fun currentPersona(): Persona? = personas.observeCurrent().first()

    /**
     * Clears the persona's AI network error. Saved results stay; with nothing saved for that search
     * the screen goes back to Recent AI searches (the query stays in the field). Nothing re-runs.
     */
    private suspend fun clearAiNetworkError() {
        val p = currentPersona() ?: return
        val run = searchAi.observe(p.id).first()
        if (run.isRunning || run.error != AppError.Network) return
        searchAi.clearError(p.id) { it == AppError.Network }
        val key = submitted.value ?: return
        val failed = run.key ?: return
        if (key.sameSearch(failed) && searches.observe(key).first() == null) submitted.value = null
    }

    private suspend fun currentMode(): SearchMode = mode.first()

    private fun withPersona(block: suspend (Long) -> Unit) {
        viewModelScope.launch {
            val p = currentPersona() ?: return@launch
            block(p.id)
        }
    }

    private suspend fun search(personaId: Long, regions: List<Region>, refresh: Boolean, mode: SearchMode? = null) {
        val text = query.text.toString().trim()
        if (text.isEmpty()) return
        val searchMode = mode ?: currentMode()
        val langs = if (searchMode == SearchMode.Ai) languages.first() else ContentLanguages.ENGLISH
        val key = SearchKey(personaId, text, searchMode, regions, langs)
        // A new search (AI or Classic) clears an AI network error; other errors stay until AI acts again.
        searchAi.clearError(personaId) { it == AppError.Network }
        submitted.value = key
        // Without the keys a mode needs, the screen shows the missing-key screen (19); nothing runs.
        if (key.mode == SearchMode.Classic) {
            if (missingClassic.first().isEmpty()) run(isMore = false) { searches.search(key, refresh) }
        } else {
            request.value = RequestState()
            if (missingAi.first().isEmpty()) searchAi.launch(key, refresh)
        }
    }

    private fun run(isMore: Boolean, block: suspend () -> AppResult<Unit>) {
        request.value = RequestState(isLoading = !isMore, isLoadingMore = isMore)
        viewModelScope.launch {
            val result = block()
            request.update {
                RequestState(error = (result as? AppResult.Failure)?.error)
            }
        }
    }

    private fun buildState(
        persona: Persona,
        defaults: List<Region>,
        quota: QuotaStatus?,
        key: SearchKey?,
        saved: SavedSearch?,
        filterValue: ShortsFilter,
        request: RequestState,
        recent: List<RecentSearch>
    ) = SearchUiState(
        persona = persona,
        regions = persona.regions,
        defaultRegions = defaults,
        filter = filterValue,
        submittedQuery = key?.query,
        saved = saved,
        isLoading = request.isLoading,
        isLoadingMore = request.isLoadingMore,
        error = request.error,
        quota = quota,
        recent = recent
    )

    /** AI mode on top of the shared state: the run's step and error, visible rows, the goal note. */
    private fun aiState(
        base: SearchUiState,
        key: SearchKey?,
        saved: SavedSearch?,
        extras: AiExtras,
        local: Local
    ): SearchUiState {
        val run = extras.run.takeIf { key != null && it.key?.sameSearch(key) == true } ?: AiSearchState()
        val goal = base.persona?.goal?.takeIf { it.isNotBlank() }
        return base.copy(
            filter = ShortsFilter.All,
            isLoading = run.isRunning,
            isLoadingMore = false,
            error = run.error,
            aiProgress = run.progress,
            aiResults = saved?.results.orEmpty().filterNot { extras.hidden.hides(it.video, HideRule.HideAll) },
            followedChannelIds = extras.followed,
            goalChanged = saved != null && saved.goalHash != goal?.let(searches::goalHash),
            undo = local.undo,
            completeUndo = local.completeUndo
        )
    }

    /** Same persona, mode, words, regions and languages (what the saved copy is keyed by). */
    private fun SearchKey.sameSearch(other: SearchKey) =
        personaId == other.personaId && mode == other.mode && normalizedQuery == other.normalizedQuery &&
            regionsKey == other.regionsKey && languages == other.languages

    private data class RequestState(
        val isLoading: Boolean = false,
        val isLoadingMore: Boolean = false,
        val error: AppError? = null
    )

    private data class Local(val undo: PickUndo? = null, val completeUndo: Video? = null)

    private data class AiExtras(
        val run: AiSearchState = AiSearchState(),
        val hidden: HiddenSet = HiddenSet(),
        val followed: Set<String> = emptySet()
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
