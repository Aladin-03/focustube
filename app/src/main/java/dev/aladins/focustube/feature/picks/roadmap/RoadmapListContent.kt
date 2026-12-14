package dev.aladins.focustube.feature.picks.roadmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.FtSearchField
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.core.designsystem.components.LimitBanner
import dev.aladins.focustube.core.designsystem.components.PrimaryButton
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
import dev.aladins.focustube.core.ui.RegionSheet
import dev.aladins.focustube.core.ui.buildStatusText
import dev.aladins.focustube.core.ui.elapsedText
import dev.aladins.focustube.core.ui.errorText
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.BuildStep
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.RoadmapSummary
import kotlin.time.Clock

/** Entry point of the Roadmap view (screen 20), shown under the Picks tabs. */
@Composable
fun RoadmapListRoute(
    onOpenRoadmap: (OpenRoadmap) -> Unit,
    onAddKey: (ApiKey) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoadmapListViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.open) {
        val open = state.open ?: return@LaunchedEffect
        viewModel.onOpened()
        onOpenRoadmap(open)
    }
    RoadmapListContent(
        state = state,
        onBuild = viewModel::onBuild,
        onRegionsApply = viewModel::onRegionsApply,
        onLanguagesApply = viewModel::onLanguagesApply,
        onOpen = { onOpenRoadmap(OpenRoadmap(it, sameTopic = false)) },
        onUndoDelete = viewModel::onUndoDelete,
        onDeleteConfirmed = viewModel::onDeleteConfirmed,
        onAddKey = onAddKey,
        modifier = modifier
    )
}

/**
 * Screen 20: topic box (prefilled with the goal, up to 300 characters), region chip for the next
 * build, Build roadmap, the status line while building, notes (error, daily limit), then
 * "YOUR ROADMAPS". A deleted roadmap shows a snackbar with Undo here.
 */
@Composable
fun RoadmapListContent(
    state: RoadmapListUiState,
    onBuild: (String) -> Unit,
    onRegionsApply: (List<dev.aladins.focustube.domain.model.Region>) -> Unit,
    onLanguagesApply: (ContentLanguages) -> Unit,
    onOpen: (Long) -> Unit,
    onUndoDelete: (Long) -> Unit,
    onDeleteConfirmed: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onAddKey: (ApiKey) -> Unit = {}
) {
    val spacing = FocusTubeTheme.spacing
    val topic = rememberTextFieldState()
    // Prefill with the goal once it has loaded (never over what the user typed).
    var prefilled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.isLoading, state.goal) {
        if (!prefilled && !state.isLoading) {
            if (topic.text.isEmpty()) topic.setTextAndPlaceCursorAtEnd(state.goal)
            prefilled = true
        }
    }
    var showRegions by rememberSaveable { mutableStateOf(false) }
    var showLanguages by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val deletedText = stringResource(R.string.roadmap_deleted)
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(state.pendingDelete) {
        val id = state.pendingDelete ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(deletedText, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) onUndoDelete(id) else onDeleteConfirmed(id)
    }
    val now = remember(state.roadmaps) { Clock.System.now() }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "build") {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    FtSearchField(
                        state = topic,
                        onSearch = { onBuild(topic.text.toString()) },
                        placeholder = stringResource(R.string.roadmap_topic_hint),
                        clearDescription = stringResource(R.string.action_clear_search),
                        maxLength = TOPIC_MAX
                    )
                    // With large text the button doesn't fit beside the chip: it moves to its own line.
                    FlowRow(
                        itemVerticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        RegionChip(
                            regionCodes = state.regions.map { it.code },
                            onClick = { showRegions = true },
                            contentDescription = stringResource(
                                R.string.regions_chip_description,
                                regionSummary(
                                    state.regions.map {
                                        it.code
                                    }
                                )
                            )
                        )
                        ContentLanguagesChip(state.languages, onClick = { showLanguages = true })
                        PrimaryButton(
                            text = stringResource(R.string.action_build_roadmap),
                            onClick = { onBuild(topic.text.toString()) },
                            enabled = state.canBuild && topic.text.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    state.progress?.let { progress ->
                        StatusLine(text = roadmapStatus(progress))
                        BuildProgressCard(progress)
                    }
                }
            }
            if (state.isLimitReached) {
                item(key = "limit") {
                    LimitBanner(
                        title = stringResource(R.string.limit_title),
                        message = stringResource(R.string.limit_message)
                    )
                }
            }
            state.error?.let { error ->
                item(key = "error") {
                    ErrorInfoBox(
                        error = error,
                        onAddKey = onAddKey,
                        retryLabel = stringResource(R.string.action_try_again).takeIf { state.canBuild },
                        onRetry = { onBuild(topic.text.toString()) }
                    )
                }
            }
            if (state.roadmaps.isEmpty()) {
                if (!state.isLoading) item(key = "intro") { InfoBox(text = stringResource(R.string.roadmap_intro)) }
            } else {
                item(key = "title") {
                    Text(
                        text = stringResource(R.string.roadmap_list_title).uppercase(),
                        style = FocusTubeTheme.typography.mono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = spacing.sm).semantics { heading() }
                    )
                }
                items(state.roadmaps, key = {
                    it.id
                }) { roadmap -> RoadmapListRow(roadmap, now, onClick = { onOpen(roadmap.id) }) }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (showRegions) {
        RegionSheet(
            title = stringResource(R.string.roadmap_next_regions_title),
            selected = state.regions,
            defaults = state.defaultRegions,
            onApply = {
                showRegions = false
                onRegionsApply(it)
            },
            onDismiss = { showRegions = false }
        )
    }
    if (showLanguages) {
        LanguageSheet(
            selected = state.languages,
            onApply = {
                showLanguages = false
                onLanguagesApply(it)
            },
            onDismiss = { showLanguages = false }
        )
    }
}

/** A saved roadmap: topic, "2 OF 5 STAGES DONE · SAVED 2 D AGO", chevron. */
@Composable
private fun RoadmapListRow(roadmap: RoadmapSummary, now: kotlin.time.Instant, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = FocusTubeTheme.spacing.touchTarget)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = FocusTubeTheme.spacing.xs)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = roadmap.topic,
                style = FocusTubeTheme.typography.videoTitle,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = pluralStringResource(
                    R.plurals.roadmap_row_status,
                    roadmap.stageCount,
                    roadmap.doneCount,
                    roadmap.stageCount,
                    elapsedText(roadmap.builtAt, now)
                ).uppercase(),
                style = FocusTubeTheme.typography.mono,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            painter = painterResource(FocusTubeIcons.ChevronRight),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Longest roadmap topic (DESIGN screen 20). */
private const val TOPIC_MAX = 300

/** The roadmap status line while a build runs: planning, finding videos, then reading them. */
@Composable
internal fun roadmapStatus(progress: BuildProgress): String = buildStatusText(
    progress,
    stringResource(
        if (progress.current ==
            BuildStep.PlanningStages
        ) {
            R.string.roadmap_planning
        } else {
            R.string.roadmap_finding
        }
    )
)
