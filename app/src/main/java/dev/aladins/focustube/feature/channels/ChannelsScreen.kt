package dev.aladins.focustube.feature.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.components.CollapsibleSection
import dev.aladins.focustube.core.designsystem.components.EmptyState
import dev.aladins.focustube.core.designsystem.components.FtSwipeToDismiss
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.core.designsystem.components.LimitBanner
import dev.aladins.focustube.core.designsystem.components.SegmentedTabs
import dev.aladins.focustube.core.designsystem.components.StatusLine
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.VideoListItem
import dev.aladins.focustube.core.ui.dayHeaderText
import dev.aladins.focustube.core.ui.errorText
import dev.aladins.focustube.domain.model.Channel
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.FeedSectionContent
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.feature.channels.components.ChannelRow
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.toJavaInstant

/** Everything the My channels screen can ask for. */
data class ChannelsActions(
    val onTabChange: (ChannelsTab) -> Unit,
    val onToggleSection: (FeedSectionContent) -> Unit,
    val onCheckNow: () -> Unit,
    val onOpenVideo: (String) -> Unit,
    val onOpenChannel: (String) -> Unit,
    val onAddChannel: () -> Unit,
    val onToggleWatchLater: (String) -> Unit,
    val onMarkComplete: (Video) -> Unit,
    val onUndoComplete: () -> Unit,
    val onCompleteUndoDismissed: () -> Unit,
    val onUnfollow: (Channel) -> Unit,
    val onUndo: () -> Unit,
    val onUndoDismissed: () -> Unit
)

/**
 * My channels (08): Feed / Channels (n). Feed: "CHECKED TODAY 08:10" with Check now, then
 * collapsible sections (This week / This month / Last 6 months) of videos with Mark complete. Channels: rows with "Latest upload"; swipe left removes one from
 * this persona (Undo). The + in the top bar opens Add channel.
 */
@Composable
fun ChannelsScreen(state: ChannelsUiState, actions: ChannelsActions, modifier: Modifier = Modifier) {
    val spacing = FocusTubeTheme.spacing
    val snackbar = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)
    val removedText = stringResource(R.string.channels_removed, state.personaName)
    LaunchedEffect(state.undo) {
        state.undo ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(removedText, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) actions.onUndo() else actions.onUndoDismissed()
    }
    val completedText = stringResource(R.string.marked_complete)
    LaunchedEffect(state.completeUndo) {
        state.completeUndo ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(completedText, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) actions.onUndoComplete() else actions.onCompleteUndoDismissed()
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            SegmentedTabs(
                options = listOf(
                    stringResource(R.string.channels_tab_feed),
                    stringResource(R.string.channels_tab_channels, state.channels.size)
                ),
                selectedIndex = state.tab.ordinal,
                onSelect = { actions.onTabChange(ChannelsTab.entries[it]) },
                modifier = Modifier.padding(horizontal = spacing.screenHorizontal, vertical = spacing.sm)
            )
            if (state.isLimitReached) {
                LimitBanner(
                    title = stringResource(R.string.limit_title),
                    message = stringResource(R.string.limit_message),
                    modifier = Modifier.padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs)
                )
            }
            when {
                state.isLoading -> Unit

                state.channels.isEmpty() ->
                    EmptyState(
                        title = stringResource(R.string.channels_empty_title),
                        message = stringResource(R.string.channels_empty_message),
                        icon = FocusTubeIcons.Channels,
                        actionLabel = stringResource(R.string.action_add_channel),
                        onAction = actions.onAddChannel
                    )

                state.tab == ChannelsTab.Feed -> Feed(state, actions)

                else -> ChannelList(state, actions)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Feed(state: ChannelsUiState, actions: ChannelsActions) {
    val spacing = FocusTubeTheme.spacing
    val now = remember(state.feed) { Clock.System.now() }
    LazyColumn(contentPadding = PaddingValues(bottom = spacing.xxl)) {
        item {
            StatusLine(
                text = checkedText(state.lastCheckedAt, state.today),
                onRefresh = actions.onCheckNow,
                refreshEnabled = state.canCheck,
                refreshDescription = stringResource(R.string.action_check_now),
                modifier = Modifier.padding(start = spacing.screenHorizontal, end = spacing.xs)
            )
        }
        val error = state.error
        if (error != null && error != AppError.QuotaExceeded) {
            item {
                val text = errorText(error)
                InfoBox(
                    text = text.title + ". " + text.message,
                    icon = text.icon,
                    modifier = Modifier.padding(horizontal = spacing.screenHorizontal)
                )
            }
        }
        if (state.feed.isEmpty) {
            item {
                EmptyState(
                    title = stringResource(R.string.feed_empty_title),
                    message = stringResource(R.string.feed_empty_message),
                    icon = FocusTubeIcons.Channels,
                    modifier = Modifier.padding(top = spacing.xxxl)
                )
            }
        }
        state.feed.sections.forEach { section ->
            item(key = "section-${section.section.key}") {
                CollapsibleSection(
                    title = stringResource(section.section.titleRes()),
                    isExpanded = !section.isCollapsed,
                    onToggle = { actions.onToggleSection(section) },
                    stateText = stringResource(
                        if (section.isCollapsed) R.string.section_collapsed else R.string.section_expanded
                    ),
                    modifier = Modifier.animateItem()
                )
            }
            if (!section.isCollapsed) {
                items(section.videos, key = { "v-${it.video.id}" }) { item ->
                    VideoListItem(
                        video = item.video,
                        marks = state.marks,
                        now = now,
                        onOpen = { actions.onOpenVideo(item.video.id) },
                        onToggleWatchLater = { actions.onToggleWatchLater(item.video.id) },
                        onToggleComplete = { actions.onMarkComplete(item.video) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

/** The title of a feed section. */
private fun FeedSection.titleRes(): Int = when (this) {
    FeedSection.ThisWeek -> R.string.feed_section_week
    FeedSection.ThisMonth -> R.string.feed_section_month
    FeedSection.LastSixMonths -> R.string.feed_section_six_months
    FeedSection.New -> R.string.feed_section_new
    FeedSection.BestForGoal -> R.string.feed_section_best
}

@Composable
private fun ChannelList(state: ChannelsUiState, actions: ChannelsActions) {
    val now = remember(state.channels) { Clock.System.now() }
    LazyColumn(contentPadding = PaddingValues(bottom = FocusTubeTheme.spacing.xxl)) {
        items(state.channels, key = { it.id }) { channel ->
            FtSwipeToDismiss(
                actionLabel = stringResource(R.string.action_remove),
                onRemove = { actions.onUnfollow(channel) },
                modifier = Modifier.animateItem()
            ) {
                ChannelRow(channel = channel, now = now, showLatestUpload = true, onClick = {
                    actions.onOpenChannel(channel.id)
                })
            }
        }
    }
}

/** "Checked today 08:10" / "Checked yesterday 18:00" / "Checked Mon 24 Nov 18:00" / "Not checked yet". */
@Composable
private fun checkedText(at: Instant?, today: LocalDate): String {
    at ?: return stringResource(R.string.channels_never_checked)
    val zone = ZoneId.systemDefault()
    val local = at.toJavaInstant().atZone(zone)
    val time = DateTimeFormatter.ofLocalizedTime(
        FormatStyle.SHORT
    ).withLocale(LocalConfiguration.current.locales[0]).format(local)
    return when (local.toLocalDate()) {
        today -> stringResource(R.string.channels_checked_today, time)
        today.minusDays(1) -> stringResource(R.string.channels_checked_yesterday, time)
        else -> stringResource(R.string.channels_checked_on, dayHeaderText(local.toLocalDate(), today), time)
    }
}
