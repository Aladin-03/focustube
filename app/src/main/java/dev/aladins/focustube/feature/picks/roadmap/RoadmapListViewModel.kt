package dev.aladins.focustube.feature.picks.roadmap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageView
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.RoadmapSummary
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.RoadmapRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.usecase.BuildRoadmapUseCase
import dev.aladins.focustube.domain.usecase.DeleteRoadmapUseCase
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the list sends the user: a roadmap, and whether it was the same topic built again with other regions. */
data class OpenRoadmap(val roadmapId: Long, val sameTopic: Boolean)

/** The Roadmap view of the Picks tab (screen 20). */
data class RoadmapListUiState(
    val isLoading: Boolean = true,
    val personaId: Long = 0,
    val goal: String = "",
    /** The regions the next build uses (the persona's until changed here; never saved on the persona). */
    val regions: List<Region> = emptyList(),
    /** v1.1: the content languages the next build uses (remembered per persona for Roadmap). */
    val languages: ContentLanguages = ContentLanguages.ENGLISH,
    val defaultRegions: List<Region> = Region.Defaults,
    val roadmaps: List<RoadmapSummary> = emptyList(),
    val progress: BuildProgress? = null,
    /** A new build's error (a rebuild's shows on its roadmap). */
    val error: AppError? = null,
    val isLimitReached: Boolean = false,
    /** A roadmap waiting for Undo after "Delete roadmap". */
    val pendingDelete: Long? = null,
    /** Open this roadmap now (a finished new build, or the same topic). */
    val open: OpenRoadmap? = null
) {
    val isBuilding: Boolean get() = progress != null
    val canBuild: Boolean get() = !isBuilding && !isLimitReached
}

/**
 * Screen 20: build a roadmap on a topic (prefilled with the goal) with this build's regions, or open
 * a saved one. A topic that already has a roadmap opens it (0 units). A finished new build opens
 * while this list is showing. Delete with Undo finishes here.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RoadmapListViewModel @Inject constructor(
    private val personas: PersonaRepository,
    settings: SettingsRepository,
    quota: QuotaRepository,
    private val roadmaps: RoadmapRepository,
    private val build: BuildRoadmapUseCase,
    private val delete: DeleteRoadmapUseCase
) : ViewModel() {
    private val persona = personas.observeCurrent().filterNotNull()

    /** This build's regions, when changed on this screen. */
    private val draftRegions = MutableStateFlow<List<Region>?>(null)
    private val open = MutableStateFlow<OpenRoadmap?>(null)

    val uiState: StateFlow<RoadmapListUiState> =
        persona.flatMapLatest { p ->
            combine(
                combine(roadmaps.observeSummaries(p.id), delete.pending, ::Pair),
                build.observe(p.id),
                combine(settings.observeDefaultRegions(), draftRegions, open, ::Triple),
                combine(
                    quota.observeToday().map { it.isExhausted }.onStart { emit(false) },
                    personas.observeLanguages(p.id, LanguageView.Roadmap),
                    ::Pair
                )
            ) { (list, pending), run, (defaults, draft, toOpen), (exhausted, languages) ->
                val autoOpen = run.builtId?.takeIf { run.roadmapId == null }?.let { OpenRoadmap(it, sameTopic = false) }
                RoadmapListUiState(
                    isLoading = false,
                    personaId = p.id,
                    goal = p.goal.orEmpty(),
                    regions = draft ?: p.regions,
                    languages = languages,
                    defaultRegions = defaults,
                    roadmaps = list.filterNot { it.id in pending },
                    progress = run.progress,
                    error = run.error?.takeIf { run.roadmapId == null && it != AppError.QuotaExceeded },
                    isLimitReached = exhausted || (run.roadmapId == null && run.error == AppError.QuotaExceeded),
                    pendingDelete = pending.firstOrNull { id -> list.any { it.id == id } },
                    open = toOpen ?: autoOpen
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RoadmapListUiState())

    /** Builds a roadmap on [topic], or opens the saved one on the same topic (with a note if the regions differ). */
    fun onBuild(topic: String) {
        val state = uiState.value
        if (topic.isBlank() || !state.canBuild) return
        viewModelScope.launch {
            val existing = roadmaps.findByTopic(state.personaId, topic)
            if (existing != null) {
                val saved = roadmaps.observe(existing).first()?.regions
                open.value = OpenRoadmap(existing, sameTopic = saved != null && saved != state.regions)
            } else {
                build.launch(state.personaId, topic.trim(), state.regions, languages = state.languages)
            }
        }
    }

    /** The screen opened [open]: don't open it again. */
    fun onOpened() {
        open.value = null
        viewModelScope.launch { build.builtShown(persona.first().id) }
    }

    fun onRegionsApply(regions: List<Region>) {
        if (regions.isNotEmpty()) draftRegions.update { regions }
    }

    /** v1.1: the next build's content languages, remembered for the persona's Roadmap view. */
    fun onLanguagesApply(languages: ContentLanguages) {
        viewModelScope.launch { personas.setLanguages(uiState.value.personaId, LanguageView.Roadmap, languages) }
    }

    fun onUndoDelete(roadmapId: Long) = delete.undo(roadmapId)

    fun onDeleteConfirmed(roadmapId: Long) = delete.confirm(roadmapId)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
