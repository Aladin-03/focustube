package dev.aladins.focustube.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aladins.focustube.domain.model.ApiKey

/** Entry point for Settings, opened from the gear in the top bar, or at [openKey] from Add key. */
@Composable
fun SettingsRoute(
    openKey: ApiKey?,
    onBack: () -> Unit,
    onOpenArchived: () -> Unit,
    onHowToGet: (ApiKey) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        actions =
            SettingsActions(
                onBack = onBack,
                onDefaultRegionsApply = viewModel::onDefaultRegionsApply,
                onOpenArchived = onOpenArchived,
                onSaveKey = viewModel::onSaveKey,
                onTestKey = viewModel::onTestKey,
                onRemoveKey = viewModel::onRemoveKey,
                onHowToGet = onHowToGet
            ),
        openKey = openKey,
        modifier = modifier
    )
}
