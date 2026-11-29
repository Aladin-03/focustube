package dev.aladins.focustube.testing

import dev.aladins.focustube.data.settings.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** The secret store in memory (no Keystore), for unit and UI tests. */
class FakeSettingsStore(initialKey: String? = null) : SettingsStore {
    val key = MutableStateFlow(initialKey)

    override val hasOpenAiKey: Flow<Boolean> = key.map { it != null }

    override suspend fun openAiKey(): String? = key.value

    override suspend fun setOpenAiKey(key: String) {
        this.key.value = key
    }

    override suspend fun clearOpenAiKey() {
        key.value = null
    }
}
