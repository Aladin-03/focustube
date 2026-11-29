package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.Region
import kotlinx.coroutines.flow.Flow

/**
 * App settings: default regions, the OpenAI key (encrypted; only whether one is saved is
 * exposed), and per persona which feed sections are collapsed.
 */
interface SettingsRepository {
    /** Regions new personas start with (Settings > Default regions). */
    fun observeDefaultRegions(): Flow<List<Region>>

    suspend fun setDefaultRegions(regions: List<Region>)

    /** Whether an OpenAI key is saved (the key itself never leaves the encrypted store). */
    fun observeHasOpenAiKey(): Flow<Boolean>

    /** Saves the key, encrypted on the phone. */
    suspend fun setOpenAiKey(key: String)

    suspend fun clearOpenAiKey()

    /** Checks the saved key with a free OpenAI call. */
    suspend fun testOpenAiKey(): AppResult<Unit>

    /** Channels feed sections this persona collapsed (remembered across restarts). */
    fun observeCollapsedSections(personaId: Long): Flow<Set<FeedSection>>

    suspend fun setSectionCollapsed(personaId: Long, section: FeedSection, collapsed: Boolean)
}
