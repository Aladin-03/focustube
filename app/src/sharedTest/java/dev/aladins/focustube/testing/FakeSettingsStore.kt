package dev.aladins.focustube.testing

import dev.aladins.focustube.data.settings.SettingsStore
import dev.aladins.focustube.domain.model.ApiKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** The secret store in memory (no Keystore), for unit and UI tests. Starts with [initialOpenAiKey]. */
class FakeSettingsStore(initialOpenAiKey: String? = null, initialYouTubeKey: String? = null) : SettingsStore {
    val keys = MutableStateFlow(
        buildMap {
            initialOpenAiKey?.let { put(ApiKey.OpenAi, it) }
            initialYouTubeKey?.let { put(ApiKey.YouTube, it) }
        }
    )

    override fun hasKey(key: ApiKey): Flow<Boolean> = keys.map { key in it }

    override suspend fun key(key: ApiKey): String? = keys.value[key]

    override suspend fun setKey(key: ApiKey, value: String) {
        keys.update { it + (key to value) }
    }

    override suspend fun clearKey(key: ApiKey) {
        keys.update { it - key }
    }
}
