package dev.aladins.focustube.feature.settings

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.domain.model.QuotaStatus
import dev.aladins.focustube.domain.model.Region

/** The result of the last OpenAI key test. */
sealed interface KeyCheck {
    data object NotTested : KeyCheck

    data object Checking : KeyCheck

    data object Works : KeyCheck

    data class Failed(val error: AppError) : KeyCheck
}

/** Everything Settings (17) shows. */
data class SettingsUiState(
    val defaultRegions: List<Region> = Region.Defaults,
    val quota: QuotaStatus? = null,
    val archivedCount: Int = 0,
    val hasOpenAiKey: Boolean = false,
    val keyCheck: KeyCheck = KeyCheck.NotTested
)
