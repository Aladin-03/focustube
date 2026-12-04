package dev.aladins.focustube.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Settings (17): the YouTube and OpenAI keys (save and test, test, remove; the same code for both),
 * default regions, the YouTube daily limit, archived personas.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    quota: QuotaRepository,
    personas: PersonaRepository
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> =
        combine(
            settings.observeDefaultRegions(),
            quota.observeToday(),
            personas.observeArchived(),
            settings.observeKeyState(ApiKey.YouTube),
            settings.observeKeyState(ApiKey.OpenAi)
        ) { regions, q, archived, youTube, openAi ->
            SettingsUiState(
                defaultRegions = regions,
                quota = q,
                archivedCount = archived.size,
                youTubeKey = youTube,
                openAiKey = openAi
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState())

    fun onDefaultRegionsApply(regions: List<Region>) {
        if (regions.isEmpty()) return
        viewModelScope.launch { settings.setDefaultRegions(regions) }
    }

    /** Saves the pasted [value] for [key] (encrypted) and tests it straight away. Blank input is ignored. */
    fun onSaveKey(key: ApiKey, value: String) {
        if (value.isBlank()) return
        viewModelScope.launch { settings.saveAndTestKey(key, value) }
    }

    /** Tests the key in use ("Key works"). */
    fun onTestKey(key: ApiKey) {
        viewModelScope.launch { settings.testKey(key) }
    }

    fun onRemoveKey(key: ApiKey) {
        viewModelScope.launch { settings.removeKey(key) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
