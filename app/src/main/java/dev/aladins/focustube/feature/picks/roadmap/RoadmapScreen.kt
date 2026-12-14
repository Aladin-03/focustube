package dev.aladins.focustube.feature.picks.roadmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.FtTopBar
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.core.designsystem.components.LimitBanner
import dev.aladins.focustube.core.designsystem.components.ReasonBox
import dev.aladins.focustube.core.designsystem.components.RegionChip
import dev.aladins.focustube.core.designsystem.components.StatusLine
import dev.aladins.focustube.core.designsystem.components.regionSummary
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.BuildProgressCard
import dev.aladins.focustube.core.ui.ContentLanguagesChip
import dev.aladins.focustube.core.ui.ErrorEmptyState
import dev.aladins.focustube.core.ui.ErrorInfoBox
import dev.aladins.focustube.core.ui.LanguageSheet
import dev.aladins.focustube.core.ui.PickOptions
import dev.aladins.focustube.core.ui.PickOptionsSheet
import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.core.ui.RegionSheet
import dev.aladins.focustube.core.ui.VideoListItem
import dev.aladins.focustube.core.ui.elapsedText
import dev.aladins.focustube.core.ui.errorText
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.RoadmapStage
import dev.aladins.focustube.domain.model.RoadmapVideo
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.feature.picks.roadmap.components.RoadmapStageHeader
import kotlin.time.Clock
import kotlinx.coroutines.launch

/** What the roadmap screen can ask for. */
data class RoadmapActions(
    val onBack: () -> Unit,
    val onOpenVideo: (String) -> Unit,
    val onRefresh: () -> Unit,
    val onRegionsApply: (List<dev.aladins.focustube.domain.model.Region>) -> Unit,
    /** v1.1: other content languages rebuild the roadmap. */
    val onLanguagesApply: (ContentLanguages) -> Unit,
    val onToggleStage: (RoadmapStage) -> Unit,
    val onToggleDone: (RoadmapStage) -> Unit,
    val onToggleWatchLater: (Video) -> Unit,
    val onToggleComplete: (Video) -> Unit,
    val onThumbDown: (Video) -> Unit,
    val onNeverShowChannel: (Video) -> Unit,
    val onAddChannel: (Video) -> Unit,
    val onUndo: () -> Unit,
    val onUndoDismissed: () -> Unit,
    val onSameTopicNoteShown: () -> Unit,
    val onDelete: () -> Unit,
    /** Opens Settings at a key that's missing or was refused. */
    val onAddKey: (ApiKey) -> Unit = {}
)

/**
 * Screen 21: Back, the topic, ⋯ (Delete roadmap); region chip and status line with Refresh; notes;
 * the stages in order as collapsible sections with a Done check and "what you'll learn"; rows with
 * reason, tags, Watch later, Mark complete and ⋯; the footer note.
 */
@Composable
fun RoadmapScreen(state: RoadmapUiState, actions: RoadmapActions, modifier: Modifier = Modifier) {
    val spacing = FocusTubeTheme.spacing
    val snackbar = remember { SnackbarHostState() }
    var showRegions by rememberSaveable { mutableStateOf(false) }
    var showLanguages by rememberSaveable { mutableStateOf(false) }
    var optionsFor by remember { mutableStateOf<Video?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val now = remember(state.roadmap?.builtAt) { Clock.System.now() }

    val undoLabel = stringResource(R.string.action_undo)
    val removedText = stringResource(R.string.roadmap_video_removed)
    val hiddenText = (state.undo as? PickUndo.HiddenChannel)?.let {
        stringResource(R.string.pick_channel_hidden, it.channelTitle)
    }
    LaunchedEffect(state.undo) {
        val undo = state.undo ?: return@LaunchedEffect
        val text = if (undo is PickUndo.HiddenChannel) hiddenText.orEmpty() else removedText
        val result = snackbar.showSnackbar(text, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) actions.onUndo() else actions.onUndoDismissed()
    }
    val sameTopicText = stringResource(R.string.roadmap_same_topic)
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.showSameTopicNote) {
        if (!state.showSameTopicNote) return@LaunchedEffect
        // In the screen's scope: marking it shown changes the key, which would cancel this effect.
        scope.launch { snackbar.showSnackbar(sameTopicText, duration = SnackbarDuration.Long) }
        actions.onSameTopicNoteShown()
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            FtTopBar(
                title = state.roadmap?.topic.orEmpty(),
                onBack = actions.onBack,
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                painterResource(FocusTubeIcons.More),
                                contentDescription = stringResource(R.string.action_more_options),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete_roadmap)) },
                                onClick = {
                                    menuOpen = false
                                    actions.onDelete()
                                }
                            )
                        }
                    }
                }
            )
            val roadmap = state.roadmap ?: run {
                if (state.isLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                return@Column
            }
            LazyColumn(
                contentPadding = PaddingValues(vertical = spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "head") {
                    Column(
                        Modifier.padding(horizontal = spacing.screenHorizontal),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            RegionChip(
                                regionCodes = roadmap.regions.map { it.code },
                                onClick = { showRegions = true },
                                contentDescription = stringResource(
                                    R.string.regions_chip_description,
                                    regionSummary(
                                        roadmap.regions.map {
                                            it.code
                                        }
                                    )
                                )
                            )
                            ContentLanguagesChip(roadmap.languages, onClick = { showLanguages = true })
                        }
                        val status =
                            state.progress?.let { roadmapStatus(it) }
                                ?: stringResource(R.string.roadmap_saved, elapsedText(roadmap.builtAt, now))
                        StatusLine(
                            text = status,
                            onRefresh = actions.onRefresh,
                            refreshEnabled = state.canRefresh,
                            refreshDescription = stringResource(R.string.roadmap_refresh_description)
                        )
                        state.progress?.let { BuildProgressCard(it) }
                        if (state.isLimitReached) {
                            LimitBanner(
                                title = stringResource(R.string.limit_title),
                                message = stringResource(R.string.limit_message)
                            )
                        }
                        state.error?.let { error ->
                            ErrorInfoBox(
                                error = error,
                                onAddKey = actions.onAddKey,
                                retryLabel = stringResource(R.string.action_try_again).takeIf { state.canRefresh },
                                onRetry = actions.onRefresh
                            )
                        }
                    }
                }
                state.stages.forEach { stage ->
                    val expanded = stage.name !in state.collapsed
                    item(key = "stage-${stage.position}") {
                        RoadmapStageHeader(
                            stage = stage,
                            isExpanded = expanded,
                            onToggle = { actions.onToggleStage(stage) },
                            onToggleDone = { actions.onToggleDone(stage) }
                        )
                    }
                    if (expanded) {
                        if (stage.videos.isEmpty()) {
                            item(key = "empty-${stage.position}") {
                                Text(
                                    text = stringResource(R.string.roadmap_stage_empty),
                                    style = FocusTubeTheme.typography.meta,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = spacing.screenHorizontal)
                                )
                            }
                        }
                        items(stage.videos, key = { "v-${it.video.id}" }) { item ->
                            RoadmapRow(item, state, actions, onMore = { optionsFor = item.video }, now = now)
                        }
                    }
                }
                item(key = "footer") {
                    Text(
                        text = stringResource(R.string.roadmap_footer),
                        style = FocusTubeTheme.typography.meta,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(
                            horizontal = spacing.screenHorizontal,
                            vertical = spacing.lg
                        )
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    val roadmap = state.roadmap
    if (showRegions && roadmap != null) {
        RegionSheet(
            title = stringResource(R.string.roadmap_regions_title),
            selected = roadmap.regions,
            defaults = state.defaultRegions,
            onApply = {
                showRegions = false
                actions.onRegionsApply(it)
            },
            onDismiss = { showRegions = false }
        )
    }
    if (showLanguages && roadmap != null) {
        LanguageSheet(
            selected = roadmap.languages,
            onApply = {
                showLanguages = false
                actions.onLanguagesApply(it)
            },
            onDismiss = { showLanguages = false }
        )
    }
    optionsFor?.let { video ->
        PickOptionsSheet(
            options =
                PickOptions(
                    videoTitle = video.title,
                    channelTitle = video.channelTitle,
                    isInWatchLater = video.id in state.marks.savedIds,
                    isFollowed = video.channelId in state.followedChannelIds,
                    onToggleWatchLater = { actions.onToggleWatchLater(video) },
                    onNotForMyGoal = { actions.onThumbDown(video) },
                    onNeverShowChannel = { actions.onNeverShowChannel(video) },
                    onAddChannel = { actions.onAddChannel(video) }
                ),
            onDismiss = { optionsFor = null }
        )
    }
}

/** A video choice: reason, tags (Watched, Completed, New voice, Short), Watch later, Mark complete, ⋯. */
@Composable
private fun RoadmapRow(
    item: RoadmapVideo,
    state: RoadmapUiState,
    actions: RoadmapActions,
    onMore: () -> Unit,
    now: kotlin.time.Instant
) {
    VideoListItem(
        video = item.video,
        marks = state.marks,
        now = now,
        onOpen = { actions.onOpenVideo(item.video.id) },
        onToggleWatchLater = { actions.onToggleWatchLater(item.video) },
        onToggleComplete = { actions.onToggleComplete(item.video) },
        showWatchedTag = true,
        isNewVoice = item.isNewVoice,
        languageTag = state.roadmap?.languages?.tagLabel(item.lang),
        below = {
            ReasonBox(
                reason = item.reason,
                note = stringResource(R.string.ranked_by_title).takeIf {
                    item.contentChecked ==
                        false
                }
            )
        },
        onMore = onMore
    )
}
