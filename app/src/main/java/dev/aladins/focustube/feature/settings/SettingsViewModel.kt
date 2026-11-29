package dev.aladins.focustube.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Settings (17): the OpenAI key (save, test, remove), default regions, the YouTube daily limit, archived personas. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    quota: QuotaRepository,
    personas: PersonaRepository
) : ViewModel() {
    private val keyCheck = MutableStateFlow<KeyCheck>(KeyCheck.NotTested)

    val uiState: StateFlow<SettingsUiState> =
        combine(
            settings.observeDefaultRegions(),
            quota.observeToday(),
            personas.observeArchived(),
            settings.observeHasOpenAiKey(),
            keyCheck
        ) { regions, q, archived, hasKey, check ->
            SettingsUiState(
                defaultRegions = regions,
                quota = q,
                archivedCount = archived.size,
                hasOpenAiKey = hasKey,
                keyCheck = check
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState())

    fun onDefaultRegionsApply(regions: List<Region>) {
        if (regions.isEmpty()) return
        viewModelScope.launch { settings.setDefaultRegions(regions) }
    }

    /** Saves the typed OpenAI key (encrypted) and tests it straight away. Blank input is ignored. */
    fun onSaveOpenAiKey(key: String) {
        if (key.isBlank()) return
        viewModelScope.launch {
            settings.setOpenAiKey(key)
            test()
        }
    }

    /** Tests the saved key with a free call ("Key works"). */
    fun onTestOpenAiKey() {
        if (keyCheck.value == KeyCheck.Checking) return
        viewModelScope.launch { test() }
    }

    fun onRemoveOpenAiKey() {
        viewModelScope.launch {
            settings.clearOpenAiKey()
            keyCheck.value = KeyCheck.NotTested
        }
    }

    private suspend fun test() {
        keyCheck.value = KeyCheck.Checking
        keyCheck.value =
            when (val result = settings.testOpenAiKey()) {
                is AppResult.Success -> KeyCheck.Works
                is AppResult.Failure -> KeyCheck.Failed(result.error)
            }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
