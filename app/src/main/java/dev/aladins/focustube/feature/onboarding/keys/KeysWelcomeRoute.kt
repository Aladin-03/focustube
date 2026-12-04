package dev.aladins.focustube.feature.onboarding.keys

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aladins.focustube.domain.model.ApiKey

/** Entry point for the keys welcome (22), shown on first open before Welcome (01). */
@Composable
fun KeysWelcomeRoute(
    onHowToGet: (ApiKey) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: KeysWelcomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    KeysWelcomeScreen(
        state = state,
        onSaveKey = viewModel::onSaveKey,
        onHowToGet = onHowToGet,
        onDone = { viewModel.onDone(onDone) },
        modifier = modifier
    )
}
