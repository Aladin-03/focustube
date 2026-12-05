package dev.aladins.focustube.feature.settings

import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyState
import dev.aladins.focustube.domain.model.QuotaStatus
import dev.aladins.focustube.domain.model.Region

/** Everything Settings (17) shows. */
data class SettingsUiState(
    val defaultRegions: List<Region> = Region.Defaults,
    val quota: QuotaStatus? = null,
    val archivedCount: Int = 0,
    val youTubeKey: KeyState = KeyState(),
    val openAiKey: KeyState = KeyState()
) {
    fun key(key: ApiKey): KeyState = when (key) {
        ApiKey.YouTube -> youTubeKey
        ApiKey.OpenAi -> openAiKey
    }
}
