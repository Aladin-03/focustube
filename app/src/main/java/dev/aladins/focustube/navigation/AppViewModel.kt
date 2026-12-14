package dev.aladins.focustube.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Persona
import dev.aladins.focustube.domain.repository.CaptionRepository
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.ContentScoreRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.PicksRepository
import dev.aladins.focustube.domain.repository.RelevanceRepository
import dev.aladins.focustube.domain.repository.SearchRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.repository.SummaryRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the app shell needs before it can show anything. */
sealed interface AppUiState {
    /** Still reading the database; the splash screen stays up. */
    data object Loading : AppUiState

    /** First open: no persona yet and the keys welcome (22) not seen. Show 22, then Welcome. */
    data object NeedsKeysIntro : AppUiState

    /** No active persona: first launch, show Welcome. */
    data object NeedsWelcome : AppUiState

    /** Show the app for [persona]. */
    data class Ready(val persona: Persona) : AppUiState
}

/**
 * Activity-level state: which persona is current, or whether the keys welcome or Welcome is needed. On start it also
 * drops saved searches, picks batches, unfollowed channels, captions, content scores and summaries older than
 * 30 days (YouTube API policy).
 */
@HiltViewModel
class AppViewModel @Inject constructor(
    repository: PersonaRepository,
    searches: SearchRepository,
    channels: ChannelRepository,
    relevance: RelevanceRepository,
    picks: PicksRepository,
    private val settings: SettingsRepository,
    captions: CaptionRepository,
    contentScores: ContentScoreRepository,
    summaries: SummaryRepository
) : ViewModel() {
    val uiState: StateFlow<AppUiState> =
        combine(
            repository.observeCurrent(),
            repository.observeActive().map { it.isNotEmpty() },
            repository.observeArchived().map { it.isNotEmpty() },
            settings.observeKeysIntroSeen()
        ) { persona, anyActive, anyArchived, introSeen ->
            when {
                persona != null -> AppUiState.Ready(persona)
                !introSeen && !anyActive && !anyArchived -> AppUiState.NeedsKeysIntro
                else -> AppUiState.NeedsWelcome
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState.Loading)

    /** Whether a YouTube key is there (without one, + on Channels is hidden). */
    val hasYouTubeKey: StateFlow<Boolean> =
        settings.observeHasKey(ApiKey.YouTube).stateIn(viewModelScope, SharingStarted.Eagerly, true)

    init {
        viewModelScope.launch {
            // The keys welcome shows only before the first persona: an updated or restored install
            // that already has personas never sees it, even if they're all deleted later.
            val anyPersona = repository.observeActive().first().isNotEmpty() ||
                repository.observeArchived().first().isNotEmpty()
            if (anyPersona) settings.setKeysIntroSeen()
        }
        viewModelScope.launch {
            // Picks and summaries first, so their videos can go in the same start's video cleanup.
            picks.removeStale()
            summaries.removeStale()
            captions.removeStale()
            contentScores.removeStale()
            searches.removeStale()
            channels.removeStale()
            relevance.removeStale()
        }
    }
}
