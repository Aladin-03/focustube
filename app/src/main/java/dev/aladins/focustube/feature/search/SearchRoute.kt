package dev.aladins.focustube.feature.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Entry point for the Search tab (AI search 11, Classic search 12). */
@Composable
fun SearchRoute(
    onOpenVideo: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        state = state,
        query = viewModel.query,
        actions =
            SearchActions(
                onSearch = viewModel::onSearch,
                onRefresh = viewModel::onRefresh,
                onLoadMore = viewModel::onLoadMore,
                onFilterChange = viewModel::onFilterChange,
                onRecentClick = viewModel::onRecentClick,
                onRecentRemove = viewModel::onRecentRemove,
                onRegionsApply = viewModel::onRegionsApply,
                onOpenVideo = onOpenVideo,
                onToggleWatchLater = viewModel::onToggleWatchLater,
                onModeChange = viewModel::onModeChange,
                onTryAgain = viewModel::onTryAgain,
                onOpenSettings = onOpenSettings,
                onToggleComplete = viewModel::onToggleComplete,
                onThumbDown = viewModel::onThumbDown,
                onNeverShowChannel = viewModel::onNeverShowChannel,
                onAddChannel = viewModel::onAddChannel,
                onUndo = viewModel::onUndo,
                onUndoDismissed = viewModel::onUndoDismissed,
                onUndoComplete = viewModel::onUndoComplete,
                onCompleteUndoDismissed = viewModel::onCompleteUndoDismissed
            ),
        modifier = modifier
    )
}
