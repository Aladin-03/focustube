package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.mapper.toRegions
import dev.aladins.focustube.data.mapper.toStoredRegions
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.youtube.YouTubeDataSource
import dev.aladins.focustube.data.settings.ApiKeys
import dev.aladins.focustube.data.settings.AppPreferences
import dev.aladins.focustube.data.settings.KeyStatus
import dev.aladins.focustube.data.settings.SettingsStore
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.KeyCheck
import dev.aladins.focustube.domain.model.KeySource
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * [SettingsRepository] on the preferences DataStore and the encrypted key store. Regions fall back
 * to [Region.Defaults]. Both keys are saved, tested and removed by the same code.
 */
@Singleton
class DefaultSettingsRepository @Inject constructor(
    private val preferences: AppPreferences,
    private val store: SettingsStore,
    private val keys: ApiKeys,
    private val keyStatus: KeyStatus,
    private val youTube: YouTubeDataSource,
    private val openAi: OpenAiDataSource,
    @ApplicationScope private val scope: CoroutineScope
) : SettingsRepository {
    override fun observeDefaultRegions(): Flow<List<Region>> = preferences.defaultRegions.map { stored ->
        stored?.toRegions()?.takeIf { it.isNotEmpty() } ?: Region.Defaults
    }

    override suspend fun setDefaultRegions(regions: List<Region>) {
        require(regions.isNotEmpty()) { "At least one default region" }
        preferences.setDefaultRegions(regions.toStoredRegions())
    }

    override fun observeKeySource(key: ApiKey): Flow<KeySource> = keys.source(key)

    override fun observeKeyCheck(key: ApiKey): Flow<KeyCheck> = keyStatus.observe(key)

    override suspend fun saveAndTestKey(key: ApiKey, value: String) {
        if (value.isBlank()) return
        store.setKey(key, value.trim())
        testKey(key)
    }

    override suspend fun testKey(key: ApiKey) {
        if (keyStatus.current(key) == KeyCheck.Checking) return
        keyStatus.set(key, KeyCheck.Checking)
        scope.launch {
            val result =
                when (key) {
                    ApiKey.YouTube -> youTube.testKey()
                    ApiKey.OpenAi -> openAi.testKey()
                }
            keyStatus.set(
                key,
                when (result) {
                    is AppResult.Success -> KeyCheck.Works
                    is AppResult.Failure -> KeyCheck.Failed(result.error)
                }
            )
        }.join()
    }

    override suspend fun removeKey(key: ApiKey) {
        store.clearKey(key)
        if (key == ApiKey.YouTube) preferences.setDevKeyOff(true)
        keyStatus.set(key, KeyCheck.NotTested)
    }

    override fun observeKeysIntroSeen(): Flow<Boolean> = preferences.keysIntroSeen

    override suspend fun setKeysIntroSeen() = preferences.setKeysIntroSeen()

    override fun observeCollapsedSections(personaId: Long): Flow<Set<FeedSection>> =
        preferences.collapsedSections(personaId).map { keys -> keys.mapNotNull(FeedSection::fromKey).toSet() }

    override suspend fun setSectionCollapsed(personaId: Long, section: FeedSection, collapsed: Boolean) =
        preferences.setSectionCollapsed(personaId, section.key, collapsed)

    override fun observeChaptersCollapsed(): Flow<Boolean> = preferences.chaptersCollapsed

    override suspend fun setChaptersCollapsed(collapsed: Boolean) = preferences.setChaptersCollapsed(collapsed)
}
