package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.KeyCheck
import dev.aladins.focustube.domain.model.KeySource
import dev.aladins.focustube.domain.model.KeyState
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.missingKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * App settings: default regions, the user's YouTube and OpenAI keys (encrypted; only where each
 * comes from and its last check are exposed, never the key), the keys welcome flag, per persona
 * which feed sections are collapsed, and whether the player's Chapters card is collapsed.
 */
interface SettingsRepository {
    /** Regions new personas start with (Settings > Default regions). */
    fun observeDefaultRegions(): Flow<List<Region>>

    suspend fun setDefaultRegions(regions: List<Region>)

    /** Where [key] comes from (saved, the debug developer key, or none). */
    fun observeKeySource(key: ApiKey): Flow<KeySource>

    /** Whether [key] can be used; without it the tabs that need it show the missing-key screen (19). */
    fun observeHasKey(key: ApiKey): Flow<Boolean> = observeKeySource(key).map { it != KeySource.None }

    /** Which of [needed] are missing, YouTube first: a tab shows the missing-key screen (19) while this isn't empty. */
    fun observeMissingKeys(needed: Set<ApiKey>): Flow<List<ApiKey>> =
        combine(observeHasKey(ApiKey.YouTube), observeHasKey(ApiKey.OpenAi)) { youTube, openAi ->
            missingKeys(needed, youTube, openAi)
        }

    /** The last check of [key]: tested in Settings or on the keys welcome, or refused during use. */
    fun observeKeyCheck(key: ApiKey): Flow<KeyCheck>

    /** [observeKeySource] and [observeKeyCheck] together, for Settings and the keys welcome. */
    fun observeKeyState(key: ApiKey): Flow<KeyState> = combine(observeKeySource(key), observeKeyCheck(key), ::KeyState)

    /**
     * Saves [value] (trimmed, encrypted on the phone), then tests it. A key that fails stays saved
     * with the error shown. Blank input is ignored.
     */
    suspend fun saveAndTestKey(key: ApiKey, value: String)

    /**
     * Tests the key in use: a free OpenAI call, or one 1-unit YouTube call (counted). Runs to the
     * end even if the screen that asked is closed, so the status never stays on "Checking…".
     */
    suspend fun testKey(key: ApiKey)

    /** Removes [key]. In a debug build, removing the YouTube key also switches off the developer key. */
    suspend fun removeKey(key: ApiKey)

    /** Whether the keys welcome (22) was already closed or passed. */
    fun observeKeysIntroSeen(): Flow<Boolean>

    suspend fun setKeysIntroSeen()

    /** Channels feed sections this persona collapsed (remembered across restarts). */
    fun observeCollapsedSections(personaId: Long): Flow<Set<FeedSection>>

    suspend fun setSectionCollapsed(personaId: Long, section: FeedSection, collapsed: Boolean)

    /** Whether the player's Chapters card is collapsed (app-wide; open by default). */
    fun observeChaptersCollapsed(): Flow<Boolean>

    suspend fun setChaptersCollapsed(collapsed: Boolean)
}
