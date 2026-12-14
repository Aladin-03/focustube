package dev.aladins.focustube.feature.picks.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.EmptyState
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.core.designsystem.components.LimitBanner
import dev.aladins.focustube.core.designsystem.components.PickCard
import dev.aladins.focustube.core.designsystem.components.ReasonBox
import dev.aladins.focustube.core.designsystem.components.RegionChip
import dev.aladins.focustube.core.designsystem.components.SecondaryButton
import dev.aladins.focustube.core.designsystem.components.StatusLine
import dev.aladins.focustube.core.designsystem.components.Tag
import dev.aladins.focustube.core.designsystem.components.TagStyle
import dev.aladins.focustube.core.designsystem.components.ThumbButton
import dev.aladins.focustube.core.designsystem.components.regionSummary
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.BuildProgressCard
import dev.aladins.focustube.core.ui.ContentLanguagesChip
import dev.aladins.focustube.core.ui.ErrorEmptyState
import dev.aladins.focustube.core.ui.ErrorInfoBox
import dev.aladins.focustube.core.ui.LanguageSheet
import dev.aladins.focustube.core.ui.LanguageTag
import dev.aladins.focustube.core.ui.PickOptions
import dev.aladins.focustube.core.ui.PickOptionsSheet
import dev.aladins.focustube.core.ui.RegionSheet
import dev.aladins.focustube.core.ui.VideoLevelMeter
import dev.aladins.focustube.core.ui.WatchLaterPill
import dev.aladins.focustube.core.ui.buildStatusText
import dev.aladins.focustube.core.ui.elapsedText
import dev.aladins.focustube.core.ui.errorText
import dev.aladins.focustube.core.ui.videoMetaDetails
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.feature.picks.PicksActions
import dev.aladins.focustube.feature.picks.PicksUiState
import kotlin.time.Clock

/**
 * For you (screen 05): goal line, "Today's picks" with the region chip, status line with Refresh,
 * notes (daily limit, goal changed, last error), the PickCards of the pages reached, then "Show
 * more" or the end line. Before the first Refresh: "Find picks for your goal".
 */
@Composable
fun ForYouContent(state: PicksUiState, actions: PicksActions, modifier: Modifier = Modifier) {
    val spacing = FocusTubeTheme.spacing
    var showRegions by rememberSaveable { mutableStateOf(false) }
    var showLanguages by rememberSaveable { mutableStateOf(false) }
    var optionsFor by remember { mutableStateOf<Pick?>(null) }
    val now = remember(state.savedAt) { Clock.System.now() }

    if (!state.hasBatch && !state.isRefreshing && state.error == null) {
        Column(modifier.fillMaxSize()) {
            if (state.isLimitReached) LimitNote(Modifier.padding(horizontal = spacing.screenHorizontal))
            EmptyState(
                title = stringResource(R.string.picks_first_title),
                message = stringResource(R.string.picks_first_message),
                icon = FocusTubeIcons.Picks,
                actionLabel = stringResource(R.string.action_find_picks).takeIf { state.canRefresh },
                onAction = actions.onRefresh
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item(key = "header") {
            Header(
                state,
                onRegions = { showRegions = true },
                onLanguages = { showLanguages = true },
                onRefresh = actions.onRefresh,
                now = now
            )
        }
        if (state.isLimitReached) item(key = "limit") { LimitNote() }
        if (state.isGoalChanged) {
            item(key = "goal-changed") {
                InfoBox(
                    text = stringResource(R.string.picks_goal_changed),
                    actionLabel = stringResource(R.string.action_refresh).takeIf { state.canRefresh },
                    onAction = actions.onRefresh
                )
            }
        }
        state.error?.let { error ->
            item(key = "error") {
                ErrorInfoBox(
                    error = error,
                    onAddKey = actions.onAddKey,
                    retryLabel = stringResource(R.string.action_try_again).takeIf { state.canRefresh },
                    onRetry = actions.onRefresh
                )
            }
        }
        if (!state.hasBatch && state.isRefreshing && state.progress == null) {
            item(key = "finding") {
                Box(Modifier.fillMaxWidth().padding(spacing.xxxl), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        items(state.picks, key = { it.video.id }) { pick ->
            PickItem(
                pick = pick,
                state = state,
                actions = actions,
                onMore = { optionsFor = pick },
                now = now,
                modifier = Modifier.animateItem()
            )
        }
        if (state.hasBatch) {
            item(key = "footer") {
                val showingMore = state.progress?.takeIf { state.isShowingMore }
                if (showingMore != null) {
                    BuildProgressCard(showingMore)
                } else if (state.hasMore) {
                    SecondaryButton(
                        text = stringResource(R.string.action_show_more),
                        onClick = actions.onShowMore,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (state.isBatchUsedUp) {
                    Text(
                        text = stringResource(R.string.picks_batch_end),
                        style = FocusTubeTheme.typography.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = spacing.lg)
                    )
                }
            }
        }
    }

    if (showRegions) {
        RegionSheet(
            title = stringResource(R.string.regions_title),
            selected = state.regions,
            defaults = state.defaultRegions,
            onApply = {
                showRegions = false
                actions.onRegionsApply(it)
            },
            onDismiss = { showRegions = false }
        )
    }
    if (showLanguages) {
        LanguageSheet(
            selected = state.languages,
            onApply = {
                showLanguages = false
                actions.onLanguagesApply(it)
            },
            onDismiss = { showLanguages = false }
        )
    }
    optionsFor?.let { pick ->
        PickOptionsSheet(
            options =
                PickOptions(
                    videoTitle = pick.video.title,
                    channelTitle = pick.video.channelTitle,
                    isInWatchLater = pick.video.id in state.watchLaterIds,
                    isFollowed = pick.video.channelId in state.followedChannelIds,
                    onToggleWatchLater = { actions.onToggleWatchLater(pick) },
                    onNotForMyGoal = { actions.onThumbDown(pick) },
                    onNeverShowChannel = { actions.onNeverShowChannel(pick) },
                    onAddChannel = { actions.onAddChannel(pick) }
                ),
            onDismiss = { optionsFor = null }
        )
    }
}

@Composable
private fun Header(
    state: PicksUiState,
    onRegions: () -> Unit,
    onLanguages: () -> Unit,
    onRefresh: () -> Unit,
    now: kotlin.time.Instant
) {
    val spacing = FocusTubeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        state.goal?.let {
            Text(
                text = it,
                style = FocusTubeTheme.typography.meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
        Text(
            text = stringResource(R.string.picks_title),
            style = FocusTubeTheme.typography.section,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            RegionChip(
                regionCodes = state.regions.map { it.code },
                onClick = onRegions,
                contentDescription = stringResource(
                    R.string.regions_chip_description,
                    regionSummary(
                        state.regions.map {
                            it.code
                        }
                    )
                )
            )
            ContentLanguagesChip(state.languages, onClick = onLanguages)
        }
        val status =
            when {
                state.isRefreshing ->
                    state.progress?.let { buildStatusText(it, stringResource(R.string.picks_finding)) }
                        ?: stringResource(R.string.picks_finding)

                state.savedAt != null ->
                    pluralStringResource(
                        R.plurals.picks_status,
                        state.picks.size,
                        state.picks.size,
                        elapsedText(state.savedAt, now)
                    )

                else -> ""
            }
        StatusLine(
            text = status,
            onRefresh = onRefresh,
            refreshEnabled = state.canRefresh,
            refreshDescription = stringResource(R.string.picks_refresh_description)
        )
        // A Refresh's steps under the status line; Show more draws its own at the bottom.
        state.progress?.takeIf { !state.isShowingMore }?.let { BuildProgressCard(it) }
    }
}

@Composable
private fun LimitNote(modifier: Modifier = Modifier) {
    LimitBanner(
        title = stringResource(R.string.limit_title),
        message = stringResource(R.string.limit_message),
        modifier = modifier
    )
}

@Composable
private fun PickItem(
    pick: Pick,
    state: PicksUiState,
    actions: PicksActions,
    onMore: () -> Unit,
    now: kotlin.time.Instant,
    modifier: Modifier = Modifier
) {
    val video = pick.video
    val languageTag = state.languages.tagLabel(pick.lang)
    PickCard(
        title = video.title,
        channel = video.channelTitle,
        meta = videoMetaDetails(video, now),
        thumbnailUrl = video.thumbnailUrl,
        durationSeconds = video.durationSeconds,
        onClick = { actions.onOpenVideo(video.id) },
        modifier = modifier,
        tags =
            if (pick.isNewVoice || video.isShort || languageTag != null) {
                {
                    if (pick.isNewVoice) Tag(stringResource(R.string.tag_new_voice), TagStyle.NewVoice)
                    if (video.isShort) Tag(stringResource(R.string.tag_short), TagStyle.Short)
                    languageTag?.let { LanguageTag(it) }
                }
            } else {
                null
            },
        reason = {
            ReasonBox(
                reason = pick.reason,
                note = stringResource(R.string.ranked_by_title).takeIf { pick.contentChecked == false },
                level = pick.level?.let { level -> { VideoLevelMeter(level) } }
            )
        },
        actions = {
            ThumbButton(
                icon = FocusTubeIcons.ThumbUp,
                iconSelected = FocusTubeIcons.ThumbUpFilled,
                label = stringResource(R.string.pick_helpful),
                isSelected = state.thumbs[video.id] == Thumb.Up,
                onClick = { actions.onThumbUp(pick) }
            )
            ThumbButton(
                icon = FocusTubeIcons.ThumbDown,
                iconSelected = FocusTubeIcons.ThumbDownFilled,
                label = stringResource(R.string.pick_not_for_my_goal),
                isSelected = false,
                onClick = { actions.onThumbDown(pick) }
            )
            Spacer(Modifier.weight(1f))
            WatchLaterPill(
                isSaved = video.id in state.watchLaterIds,
                onToggle = { actions.onToggleWatchLater(pick) },
                label = stringResource(R.string.action_later)
            )
            IconButton(onClick = onMore) {
                Icon(
                    painterResource(FocusTubeIcons.More),
                    contentDescription = stringResource(R.string.action_more_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}
