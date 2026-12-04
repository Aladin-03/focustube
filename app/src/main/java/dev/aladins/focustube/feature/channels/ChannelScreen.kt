package dev.aladins.focustube.feature.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.format.compactCount
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.components.ChannelAvatar
import dev.aladins.focustube.core.designsystem.components.EmptyState
import dev.aladins.focustube.core.designsystem.components.FtFilterChip
import dev.aladins.focustube.core.designsystem.components.FtTextButton
import dev.aladins.focustube.core.designsystem.components.FtTopBar
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.core.designsystem.components.LimitBanner
import dev.aladins.focustube.core.designsystem.components.META_SEPARATOR
import dev.aladins.focustube.core.designsystem.components.SecondaryButton
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.ErrorEmptyState
import dev.aladins.focustube.core.ui.ErrorInfoBox
import dev.aladins.focustube.core.ui.VideoListItem
import dev.aladins.focustube.core.ui.errorText
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Video
import kotlin.time.Clock
import kotlin.time.Instant

/** Entry point for a channel page (10). */
@Composable
fun ChannelRoute(
    onBack: () -> Unit,
    onOpenVideo: (String) -> Unit,
    onAddKey: (ApiKey) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChannelViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ChannelScreen(
        state = state,
        actions =
            ChannelActions(
                onBack = onBack,
                onOpenVideo = onOpenVideo,
                onSort = viewModel::onSort,
                onLoadMore = viewModel::onLoadMore,
                onFollow = viewModel::onFollow,
                onUnfollow = viewModel::onUnfollow,
                onUndo = viewModel::onUndo,
                onUndoDismissed = viewModel::onUndoDismissed,
                onToggleWatchLater = viewModel::onToggleWatchLater,
                onToggleComplete = viewModel::onToggleComplete,
                onAddKey = onAddKey
            ),
        modifier = modifier
    )
}

/** Everything the channel page can ask for. */
data class ChannelActions(
    val onBack: () -> Unit,
    val onOpenVideo: (String) -> Unit,
    val onSort: (UploadSort) -> Unit,
    val onLoadMore: () -> Unit,
    val onFollow: () -> Unit,
    val onUnfollow: () -> Unit,
    val onUndo: () -> Unit,
    val onUndoDismissed: () -> Unit,
    val onToggleWatchLater: (String) -> Unit,
    val onToggleComplete: (Video) -> Unit,
    /** Opens Settings at a key that's missing or was refused. */
    val onAddKey: (ApiKey) -> Unit = {}
)

/**
 * Channel page (10): avatar, name, subscribers and videos, "Remove from [persona]" (with Undo) or
 * "Add to [persona]", sort chips Newest / Popular / Best for your goal (goal persona with a key
 * that follows the channel; rows then show levels), uploads, More uploads.
 */
@Composable
fun ChannelScreen(state: ChannelUiState, actions: ChannelActions, modifier: Modifier = Modifier) {
    val now = remember(state.uploads) { Clock.System.now() }
    val snackbar = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)
    val removedText = stringResource(R.string.channels_removed, state.personaName)
    LaunchedEffect(state.undo) {
        state.undo ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(removedText, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) actions.onUndo() else actions.onUndoDismissed()
    }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ChannelContent(state, actions, now)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ChannelContent(state: ChannelUiState, actions: ChannelActions, now: Instant) {
    val spacing = FocusTubeTheme.spacing
    val channel = state.channel
    Column(Modifier.fillMaxSize()) {
        FtTopBar(title = channel?.title.orEmpty(), onBack = actions.onBack)
        val error = state.error
        when {
            channel == null && state.isLoading ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }

            channel == null -> {
                ErrorEmptyState(error ?: AppError.NotFound, actions.onAddKey)
            }

            else ->
                LazyColumn(contentPadding = PaddingValues(bottom = spacing.xxl)) {
                    item {
                        Column(Modifier.padding(horizontal = spacing.screenHorizontal)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ChannelAvatar(name = channel.title, imageUrl = channel.avatarUrl, size = 64.dp)
                                Spacer(Modifier.width(spacing.lg))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = channel.title,
                                        style = FocusTubeTheme.typography.section,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    Text(
                                        text = headerMeta(channel.subscriberCount, channel.videoCount),
                                        style = FocusTubeTheme.typography.meta,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Box(Modifier.padding(top = spacing.sm)) {
                                if (state.isFollowed) {
                                    FtTextButton(
                                        text = stringResource(R.string.channel_remove_from, state.personaName),
                                        onClick = actions.onUnfollow
                                    )
                                } else {
                                    SecondaryButton(
                                        text = stringResource(R.string.channel_add_to, state.personaName),
                                        onClick = actions.onFollow
                                    )
                                }
                            }
                            if (state.isLimitReached) {
                                LimitBanner(
                                    title = stringResource(R.string.limit_title),
                                    message = stringResource(R.string.limit_message),
                                    modifier = Modifier.padding(vertical = spacing.sm)
                                )
                            }
                            state.error?.takeIf { it != AppError.QuotaExceeded }?.let { shown ->
                                ErrorInfoBox(
                                    error = shown,
                                    onAddKey = actions.onAddKey,
                                    modifier = Modifier.padding(vertical = spacing.sm)
                                )
                            }
                            // With large text a chip that doesn't fit moves to the next line.
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                                modifier = Modifier.padding(vertical = spacing.sm)
                            ) {
                                FtFilterChip(stringResource(R.string.sort_newest), state.sort == UploadSort.Newest, {
                                    actions.onSort(UploadSort.Newest)
                                })
                                FtFilterChip(stringResource(R.string.sort_popular), state.sort == UploadSort.Popular, {
                                    actions.onSort(UploadSort.Popular)
                                })
                                if (state.canSortByGoal) {
                                    FtFilterChip(
                                        stringResource(R.string.sort_best),
                                        state.sort == UploadSort.BestForGoal,
                                        { actions.onSort(UploadSort.BestForGoal) }
                                    )
                                }
                            }
                        }
                    }
                    items(state.uploads, key = { it.id }) { video ->
                        VideoListItem(
                            video = video,
                            marks = state.marks,
                            now = now,
                            onOpen = { actions.onOpenVideo(video.id) },
                            onToggleWatchLater = { actions.onToggleWatchLater(video.id) },
                            onToggleComplete = { actions.onToggleComplete(video) },
                            level = state.relevance[video.id]?.level?.takeIf { state.sort == UploadSort.BestForGoal }
                        )
                    }
                    state.moreError?.takeIf { it != AppError.QuotaExceeded }?.let { shown ->
                        item {
                            ErrorInfoBox(
                                error = shown,
                                onAddKey = actions.onAddKey,
                                modifier = Modifier.padding(horizontal = spacing.screenHorizontal)
                            )
                        }
                    }
                    if (channel.hasMoreUploads) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(spacing.lg), contentAlignment = Alignment.Center) {
                                if (state.isLoadingMore) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                } else {
                                    SecondaryButton(
                                        text = stringResource(R.string.action_more_uploads),
                                        onClick = actions.onLoadMore,
                                        enabled = state.canLoadMore
                                    )
                                }
                            }
                        }
                    }
                }
        }
    }
}

/** "48K subscribers · 312 videos". */
@Composable
private fun headerMeta(subscribers: Long?, videos: Long?): String = listOfNotNull(
    subscribers?.let {
        pluralStringResource(
            R.plurals.channel_subscribers,
            it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            compactCount(it)
        )
    },
    videos?.let {
        pluralStringResource(
            R.plurals.channel_videos,
            it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            compactCount(it)
        )
    }
).joinToString(META_SEPARATOR)
