package dev.aladins.focustube.data.settings

import dev.aladins.focustube.domain.model.ApiKey
import kotlinx.coroutines.flow.Flow

/**
 * Secret settings, stored encrypted on the phone: the YouTube and OpenAI keys each user pastes in
 * the app. Both go through the same functions. A key never leaves this store except to go into a
 * YouTube or OpenAI request, and is never logged.
 */
interface SettingsStore {
    /** Whether [key] is saved (without reading it). */
    fun hasKey(key: ApiKey): Flow<Boolean>

    /** The saved [key], or null if none (or it can no longer be decrypted). */
    suspend fun key(key: ApiKey): String?

    suspend fun setKey(key: ApiKey, value: String)

    suspend fun clearKey(key: ApiKey)
}
