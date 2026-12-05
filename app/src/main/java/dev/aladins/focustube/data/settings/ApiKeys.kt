package dev.aladins.focustube.data.settings

import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeySource
import java.util.Optional
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/**
 * The key each call uses: the one saved in [SettingsStore], else (debug builds only, YouTube only)
 * the developer key, unless it was switched off. The single place that decides this, used by the
 * YouTube interceptor, the OpenAI data source and Settings.
 */
@Singleton
class ApiKeys @Inject constructor(
    private val store: SettingsStore,
    private val preferences: AppPreferences,
    private val devKey: Optional<DevYouTubeKey>
) {
    /** Where [key] currently comes from; [KeySource.None] means the tabs show the missing-key screen. */
    fun source(key: ApiKey): Flow<KeySource> = combine(store.hasKey(key), preferences.devKeyOff) { saved, devOff ->
        when {
            saved -> KeySource.Saved
            key == ApiKey.YouTube && !devOff && hasDevKey() -> KeySource.Developer
            else -> KeySource.None
        }
    }.distinctUntilChanged()

    /** The key to send, or null if there is none (the call must then fail before anything is sent). */
    suspend fun value(key: ApiKey): String? {
        store.key(key)?.takeIf { it.isNotBlank() }?.let { return it }
        if (key != ApiKey.YouTube || preferences.devKeyOff.first()) return null
        return devKey.orElse(null)?.value()?.takeIf { it.isNotBlank() }
    }

    private fun hasDevKey(): Boolean = devKey.orElse(null)?.value()?.isNotBlank() == true
}
