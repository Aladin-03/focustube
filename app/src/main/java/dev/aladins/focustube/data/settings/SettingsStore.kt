package dev.aladins.focustube.data.settings

import kotlinx.coroutines.flow.Flow

/**
 * Secret settings, stored encrypted on the phone: the OpenAI key each user types in Settings.
 * The key never leaves this store except to go into the Authorization header of an OpenAI call,
 * and is never logged.
 */
interface SettingsStore {
    /** Whether a key is saved (without reading it). */
    val hasOpenAiKey: Flow<Boolean>

    /** The saved key, or null if none (or it can no longer be decrypted). */
    suspend fun openAiKey(): String?

    suspend fun setOpenAiKey(key: String)

    suspend fun clearOpenAiKey()
}
