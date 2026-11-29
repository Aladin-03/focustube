package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.mapper.toRegions
import dev.aladins.focustube.data.mapper.toStoredRegions
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.settings.AppPreferences
import dev.aladins.focustube.data.settings.SettingsStore
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [SettingsRepository] on the plain preferences DataStore. Falls back to [Region.Defaults]. */
@Singleton
class DefaultSettingsRepository @Inject constructor(
    private val preferences: AppPreferences,
    private val store: SettingsStore,
    private val openAi: OpenAiDataSource
) : SettingsRepository {
    override fun observeDefaultRegions(): Flow<List<Region>> = preferences.defaultRegions.map { stored ->
        stored?.toRegions()?.takeIf { it.isNotEmpty() } ?: Region.Defaults
    }

    override suspend fun setDefaultRegions(regions: List<Region>) {
        require(regions.isNotEmpty()) { "At least one default region" }
        preferences.setDefaultRegions(regions.toStoredRegions())
    }

    override fun observeHasOpenAiKey(): Flow<Boolean> = store.hasOpenAiKey

    override suspend fun setOpenAiKey(key: String) {
        require(key.isNotBlank()) { "Empty key" }
        store.setOpenAiKey(key.trim())
    }

    override suspend fun clearOpenAiKey() = store.clearOpenAiKey()

    override suspend fun testOpenAiKey(): AppResult<Unit> = openAi.testKey()

    override fun observeCollapsedSections(personaId: Long): Flow<Set<FeedSection>> =
        preferences.collapsedSections(personaId).map { keys -> keys.mapNotNull(FeedSection::fromKey).toSet() }

    override suspend fun setSectionCollapsed(personaId: Long, section: FeedSection, collapsed: Boolean) =
        preferences.setSectionCollapsed(personaId, section.key, collapsed)
}
