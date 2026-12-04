package dev.aladins.focustube.data.settings

import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyCheck
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * The last known check of each key, in memory only (forgotten when the app closes). Updated by a
 * test in Settings or on the keys welcome, and by a call that YouTube or OpenAI refused, so
 * Settings shows a key as failed as soon as a tab finds out.
 */
@Singleton
class KeyStatus @Inject constructor() {
    private val checks = MutableStateFlow<Map<ApiKey, KeyCheck>>(emptyMap())

    fun observe(key: ApiKey): Flow<KeyCheck> = checks.map { it[key] ?: KeyCheck.NotTested }.distinctUntilChanged()

    fun current(key: ApiKey): KeyCheck = checks.value[key] ?: KeyCheck.NotTested

    fun set(key: ApiKey, check: KeyCheck) {
        checks.update { it + (key to check) }
    }
}
