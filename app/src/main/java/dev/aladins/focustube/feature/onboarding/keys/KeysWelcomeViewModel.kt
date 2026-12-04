package dev.aladins.focustube.feature.onboarding.keys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyState
import dev.aladins.focustube.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the keys welcome (22) shows: each key's state, as in Settings. */
data class KeysWelcomeUiState(val youTubeKey: KeyState = KeyState(), val openAiKey: KeyState = KeyState()) {
    fun key(key: ApiKey): KeyState = when (key) {
        ApiKey.YouTube -> youTubeKey
        ApiKey.OpenAi -> openAiKey
    }
}

/**
 * Keys welcome (22): save and test each key through the same code as Settings. Close and Continue
 * both mark it seen, so it never shows again.
 */
@HiltViewModel
class KeysWelcomeViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    val uiState: StateFlow<KeysWelcomeUiState> =
        combine(
            settings.observeKeyState(ApiKey.YouTube),
            settings.observeKeyState(ApiKey.OpenAi),
            ::KeysWelcomeUiState
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), KeysWelcomeUiState())

    /** Saves the pasted [value] for [key] and tests it. Blank input is ignored. */
    fun onSaveKey(key: ApiKey, value: String) {
        if (value.isBlank()) return
        viewModelScope.launch { settings.saveAndTestKey(key, value) }
    }

    /** Close or Continue: never show this screen again, then [onDone] (to Welcome, 01). */
    fun onDone(onDone: () -> Unit) {
        viewModelScope.launch {
            settings.setKeysIntroSeen()
            onDone()
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
