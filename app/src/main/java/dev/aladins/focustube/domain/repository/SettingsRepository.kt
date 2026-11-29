package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.Region
import kotlinx.coroutines.flow.Flow

/** App settings that are not secret: default regions, and per persona which feed sections are collapsed. */
interface SettingsRepository {
    /** Regions new personas start with (Settings > Default regions). */
    fun observeDefaultRegions(): Flow<List<Region>>

    suspend fun setDefaultRegions(regions: List<Region>)

    /** Channels feed sections this persona collapsed (remembered across restarts). */
    fun observeCollapsedSections(personaId: Long): Flow<Set<FeedSection>>

    suspend fun setSectionCollapsed(personaId: Long, section: FeedSection, collapsed: Boolean)
}
