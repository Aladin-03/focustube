package dev.aladins.focustube.feature.picks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.feature.picks.roadmap.OpenRoadmap

/** Entry point for the Picks tab (05, 06, 07, 19). */
@Composable
fun PicksRoute(
    onOpenVideo: (String) -> Unit,
    onEditPersona: (Long) -> Unit,
    onAddKey: (ApiKey) -> Unit,
    onHowToGet: (ApiKey) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenRoadmap: (OpenRoadmap) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PicksViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PicksScreen(
        state = state,
        actions =
            PicksActions(
                onViewChange = viewModel::onViewChange,
                onRefresh = viewModel::onRefresh,
                onShowMore = viewModel::onShowMore,
                onOpenVideo = onOpenVideo,
                onThumbUp = viewModel::onThumbUp,
                onThumbDown = viewModel::onThumbDown,
                onNeverShowChannel = viewModel::onNeverShowChannel,
                onToggleWatchLater = viewModel::onToggleWatchLater,
                onAddChannel = viewModel::onAddChannel,
                onRegionsApply = viewModel::onRegionsApply,
                onLanguagesApply = viewModel::onLanguagesApply,
                onUndo = viewModel::onUndo,
                onUndoDismissed = viewModel::onUndoDismissed,
                onAddGoal = { onEditPersona(state.personaId) },
                onAddKey = onAddKey,
                onHowToGet = onHowToGet,
                onOpenSearch = onOpenSearch,
                onOpenRoadmap = onOpenRoadmap
            ),
        modifier = modifier
    )
}
