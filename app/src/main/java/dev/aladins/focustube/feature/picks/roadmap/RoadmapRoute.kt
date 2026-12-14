package dev.aladins.focustube.feature.picks.roadmap

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aladins.focustube.domain.model.ApiKey

/** Entry point for a saved roadmap (21). Leaves when it is deleted (the list offers Undo). */
@Composable
fun RoadmapRoute(
    onBack: () -> Unit,
    onOpenVideo: (String) -> Unit,
    onAddKey: (ApiKey) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoadmapViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isGone) {
        if (state.isGone) onBack()
    }
    RoadmapScreen(
        state = state,
        actions =
            RoadmapActions(
                onBack = onBack,
                onOpenVideo = onOpenVideo,
                onRefresh = viewModel::onRefresh,
                onRegionsApply = viewModel::onRegionsApply,
                onLanguagesApply = viewModel::onLanguagesApply,
                onToggleStage = viewModel::onToggleStage,
                onToggleDone = viewModel::onToggleDone,
                onToggleWatchLater = viewModel::onToggleWatchLater,
                onToggleComplete = viewModel::onToggleComplete,
                onThumbDown = viewModel::onThumbDown,
                onNeverShowChannel = viewModel::onNeverShowChannel,
                onAddChannel = viewModel::onAddChannel,
                onUndo = viewModel::onUndo,
                onUndoDismissed = viewModel::onUndoDismissed,
                onSameTopicNoteShown = viewModel::onSameTopicNoteShown,
                onDelete = viewModel::onDelete,
                onAddKey = onAddKey
            ),
        modifier = modifier
    )
}
