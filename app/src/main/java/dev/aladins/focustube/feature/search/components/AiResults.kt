package dev.aladins.focustube.feature.search.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.core.designsystem.components.ReasonBox
import dev.aladins.focustube.core.designsystem.components.StatusLine
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.BuildProgressCard
import dev.aladins.focustube.core.ui.ErrorEmptyState
import dev.aladins.focustube.core.ui.ErrorInfoBox
import dev.aladins.focustube.core.ui.PickOptions
import dev.aladins.focustube.core.ui.PickOptionsSheet
import dev.aladins.focustube.core.ui.VideoLevelMeter
import dev.aladins.focustube.core.ui.VideoListItem
import dev.aladins.focustube.core.ui.buildStatusText
import dev.aladins.focustube.core.ui.elapsedText
import dev.aladins.focustube.core.ui.errorText
import dev.aladins.focustube.core.ui.oneLine
import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.BuildStep
import dev.aladins.focustube.domain.model.SearchResult
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.feature.search.SearchActions
import dev.aladins.focustube.feature.search.SearchUiState
import kotlin.time.Instant

/** "SEARCHING…", "RANKING…", then "READING THE VIDEOS…" while an AI search runs. */
@Composable
fun aiStepText(progress: BuildProgress): String = buildStatusText(
    progress,
    stringResource(
        if (progress.current == BuildStep.ChoosingByTitle) R.string.search_ai_ranking else R.string.search_ai_searching
    )
)

/**
 * AI search results (11): the status line (count and age with Refresh, or the running step), the
 * goal-changed note, an error or no-matches note over the saved results, then the rows. No More
 * results: the 15 are the answer.
 */
@Composable
fun AiResultsList(state: SearchUiState, actions: SearchActions, now: Instant, modifier: Modifier = Modifier) {
    val spacing = FocusTubeTheme.spacing
    val saved = state.saved ?: return
    var optionsFor by remember { mutableStateOf<Video?>(null) }
    val boxPadding = Modifier.padding(horizontal = spacing.screenHorizontal, vertical = spacing.sm)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = spacing.xxl)) {
        item {
            val progress = state.aiProgress
            StatusLine(
                text = if (progress != null) {
                    aiStepText(progress)
                } else {
                    pluralStringResource(
                        R.plurals.search_results_saved,
                        state.aiResults.size,
                        state.aiResults.size,
                        elapsedText(saved.savedAt, now)
                    )
                },
                onRefresh = actions.onRefresh,
                refreshEnabled = state.canRefresh,
                refreshDescription = stringResource(R.string.action_refresh),
                modifier = Modifier.padding(start = spacing.screenHorizontal, end = spacing.xs)
            )
        }
        state.aiProgress?.let { progress -> item(key = "progress") { BuildProgressCard(progress, boxPadding) } }
        if (state.goalChanged) {
            item { InfoBox(text = stringResource(R.string.search_goal_changed), modifier = boxPadding) }
        }
        val error = state.error
        if (error == AppError.NoResults) {
            item {
                InfoBox(
                    text = oneLine(
                        stringResource(R.string.search_ai_no_matches_title),
                        stringResource(R.string.search_ai_no_matches_message)
                    ),
                    icon = FocusTubeIcons.Search,
                    modifier = boxPadding
                )
            }
        } else if (error != null && error != AppError.QuotaExceeded) {
            item {
                ErrorInfoBox(
                    error = error,
                    onAddKey = actions.onAddKey,
                    retryLabel = stringResource(R.string.action_try_again),
                    onRetry = actions.onTryAgain,
                    modifier = boxPadding
                )
            }
        }
        items(state.aiResults, key = { it.video.id }) { result ->
            AiSearchRow(result, state, actions, now, onMore = { optionsFor = result.video })
        }
    }

    optionsFor?.let { video ->
        PickOptionsSheet(
            options = PickOptions(
                videoTitle = video.title,
                channelTitle = video.channelTitle,
                isInWatchLater = video.id in state.marks.savedIds,
                isFollowed = video.channelId in state.followedChannelIds,
                onToggleWatchLater = { actions.onToggleWatchLater(video.id) },
                onNotForMyGoal = { actions.onThumbDown(video) },
                onNeverShowChannel = { actions.onNeverShowChannel(video) },
                onAddChannel = { actions.onAddChannel(video) },
                showNotForMyGoal = state.hasGoal
            ),
            onDismiss = { optionsFor = null }
        )
    }
}

/** A result: reason box with level; Your channel, New voice, Short, Completed tags; Watch later, Mark complete, ⋯. */
@Composable
private fun AiSearchRow(
    result: SearchResult,
    state: SearchUiState,
    actions: SearchActions,
    now: Instant,
    onMore: () -> Unit
) {
    val video = result.video
    VideoListItem(
        video = video,
        marks = state.marks,
        now = now,
        onOpen = { actions.onOpenVideo(video.id) },
        onToggleWatchLater = { actions.onToggleWatchLater(video.id) },
        onToggleComplete = { actions.onToggleComplete(video) },
        isNewVoice = result.isNewVoice,
        isYourChannel = video.channelId in state.followedChannelIds,
        languageTag = state.languages.tagLabel(result.lang),
        below = result.reason?.let { reason ->
            {
                ReasonBox(
                    reason = reason,
                    note = stringResource(R.string.ranked_by_title).takeIf { result.contentChecked == false },
                    level = result.level?.let { level -> { VideoLevelMeter(level) } }
                )
            }
        },
        onMore = onMore
    )
}

/** While the first copy of an AI search runs: the status line and the step-by-step progress (or a spinner). */
@Composable
fun AiSearching(progress: BuildProgress?, modifier: Modifier = Modifier) {
    val spacing = FocusTubeTheme.spacing
    Box(modifier.fillMaxSize()) {
        if (progress != null) {
            Column(Modifier.padding(horizontal = spacing.screenHorizontal)) {
                StatusLine(text = aiStepText(progress))
                BuildProgressCard(progress)
            }
        } else {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.primary)
        }
    }
}
