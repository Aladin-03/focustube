package dev.aladins.focustube.feature.picks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.EmptyState
import dev.aladins.focustube.core.designsystem.components.SegmentedTabs
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.feature.picks.components.ForYouContent
import dev.aladins.focustube.feature.picks.roadmap.OpenRoadmap
import dev.aladins.focustube.feature.picks.roadmap.RoadmapListRoute

/** What the Picks screen can ask for. */
data class PicksActions(
    val onViewChange: (PicksView) -> Unit,
    val onRefresh: () -> Unit,
    val onShowMore: () -> Unit,
    val onOpenVideo: (String) -> Unit,
    val onThumbUp: (Pick) -> Unit,
    val onThumbDown: (Pick) -> Unit,
    val onNeverShowChannel: (Pick) -> Unit,
    val onToggleWatchLater: (Pick) -> Unit,
    val onAddChannel: (Pick) -> Unit,
    val onRegionsApply: (List<Region>) -> Unit,
    val onUndo: () -> Unit,
    val onUndoDismissed: () -> Unit,
    val onAddGoal: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenSearch: () -> Unit,
    /** Opens a saved roadmap (screen 21). */
    val onOpenRoadmap: (OpenRoadmap) -> Unit = {}
)

/**
 * Picks tab. No goal: screen 06, no tabs. Otherwise SegmentedTabs For you / Roadmap; without an
 * OpenAI key both views show screen 19; Roadmap shows the roadmap list (20).
 */
@Composable
fun PicksScreen(state: PicksUiState, actions: PicksActions, modifier: Modifier = Modifier) {
    val snackbar = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)
    val removedText = stringResource(R.string.pick_removed)
    val hiddenText = (state.undo as? PickUndo.HiddenChannel)?.let {
        stringResource(R.string.pick_channel_hidden, it.channelTitle)
    }
    LaunchedEffect(state.undo) {
        val undo = state.undo ?: return@LaunchedEffect
        val text = if (undo is PickUndo.HiddenChannel) hiddenText.orEmpty() else removedText
        val result = snackbar.showSnackbar(text, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) actions.onUndo() else actions.onUndoDismissed()
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when {
            state.isLoading -> Unit

            !state.hasGoal ->
                EmptyState(
                    title = stringResource(R.string.picks_no_goal_title),
                    message = stringResource(R.string.picks_no_goal_message),
                    icon = FocusTubeIcons.Picks,
                    actionLabel = stringResource(R.string.action_add_goal),
                    onAction = actions.onAddGoal,
                    linkLabel = stringResource(R.string.action_search_instead),
                    onLink = actions.onOpenSearch
                )

            else -> Column(Modifier.fillMaxSize()) {
                SegmentedTabs(
                    options = listOf(
                        stringResource(R.string.picks_tab_for_you),
                        stringResource(R.string.picks_tab_roadmap)
                    ),
                    selectedIndex = state.view.ordinal,
                    onSelect = { actions.onViewChange(PicksView.entries[it]) },
                    modifier = Modifier.padding(
                        horizontal = FocusTubeTheme.spacing.screenHorizontal,
                        vertical = FocusTubeTheme.spacing.sm
                    )
                )
                when {
                    !state.hasKey ->
                        EmptyState(
                            title = stringResource(R.string.picks_no_key_title),
                            message = stringResource(R.string.picks_no_key_message),
                            icon = FocusTubeIcons.Settings,
                            actionLabel = stringResource(R.string.action_open_settings),
                            onAction = actions.onOpenSettings,
                            linkLabel = stringResource(R.string.action_use_classic_search),
                            onLink = actions.onOpenSearch
                        )

                    state.view == PicksView.Roadmap -> RoadmapListRoute(onOpenRoadmap = actions.onOpenRoadmap)

                    else -> ForYouContent(state, actions)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/** Callbacks that do nothing (previews and tests). */
internal val NoPicksActions = PicksActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})

@PreviewLightDark
@Composable
private fun PicksNoGoalPreview() {
    FocusTubeTheme { PicksScreen(PicksUiState(isLoading = false), NoPicksActions) }
}

@PreviewLightDark
@Composable
private fun PicksFirstVisitPreview() {
    FocusTubeTheme {
        PicksScreen(
            PicksUiState(isLoading = false, goal = "Learn fingerstyle guitar", regions = Region.Defaults),
            NoPicksActions
        )
    }
}
