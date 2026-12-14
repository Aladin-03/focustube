package dev.aladins.focustube.feature.search

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.components.EmptyState
import dev.aladins.focustube.core.designsystem.components.FtFilterChip
import dev.aladins.focustube.core.designsystem.components.FtSearchField
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.core.designsystem.components.LimitBanner
import dev.aladins.focustube.core.designsystem.components.PersonaAvatar
import dev.aladins.focustube.core.designsystem.components.RegionChip
import dev.aladins.focustube.core.designsystem.components.SecondaryButton
import dev.aladins.focustube.core.designsystem.components.SegmentedTabs
import dev.aladins.focustube.core.designsystem.components.StatusLine
import dev.aladins.focustube.core.designsystem.components.regionSummary
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.ContentLanguagesChip
import dev.aladins.focustube.core.ui.ErrorEmptyState
import dev.aladins.focustube.core.ui.ErrorInfoBox
import dev.aladins.focustube.core.ui.LanguageSheet
import dev.aladins.focustube.core.ui.MissingKeyState
import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.core.ui.RegionSheet
import dev.aladins.focustube.core.ui.VideoListItem
import dev.aladins.focustube.core.ui.elapsedText
import dev.aladins.focustube.core.ui.errorText
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.RecentSearch
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.SearchMode
import dev.aladins.focustube.domain.model.ShortsFilter
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.feature.search.components.AiResultsList
import dev.aladins.focustube.feature.search.components.AiSearching
import dev.aladins.focustube.feature.search.components.RecentSearchRow
import kotlin.time.Clock
import kotlin.time.Instant

/** Everything the Search screen can ask for. */
data class SearchActions(
    val onSearch: () -> Unit,
    val onRefresh: () -> Unit,
    val onLoadMore: () -> Unit,
    val onFilterChange: (ShortsFilter) -> Unit,
    val onRecentClick: (RecentSearch) -> Unit,
    val onRecentRemove: (RecentSearch) -> Unit,
    val onRegionsApply: (List<Region>) -> Unit,
    /** v1.1: AI search's content languages. */
    val onLanguagesApply: (ContentLanguages) -> Unit,
    val onOpenVideo: (String) -> Unit,
    val onToggleWatchLater: (String) -> Unit,
    val onModeChange: (SearchMode) -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onAddKey: (ApiKey) -> Unit = {},
    val onHowToGet: (ApiKey) -> Unit = {},
    val onToggleComplete: (Video) -> Unit = {},
    val onThumbDown: (Video) -> Unit = {},
    val onNeverShowChannel: (Video) -> Unit = {},
    val onAddChannel: (Video) -> Unit = {},
    val onUndo: () -> Unit = {},
    val onUndoDismissed: () -> Unit = {},
    val onUndoComplete: () -> Unit = {},
    val onCompleteUndoDismissed: () -> Unit = {}
)

/**
 * Search: field with the persona avatar, the AI / Classic toggle, region chip (Classic adds
 * All / Videos / Shorts), the daily-limit banner, then Recent, results, or an empty/error state.
 * AI search (11) is [AiBody]; Classic search (12) is unchanged. Stateless apart from the region
 * sheet and the snackbars.
 */
@Composable
fun SearchScreen(state: SearchUiState, query: TextFieldState, actions: SearchActions, modifier: Modifier = Modifier) {
    val spacing = FocusTubeTheme.spacing
    var regionSheetOpen by rememberSaveable { mutableStateOf(false) }
    var languageSheetOpen by rememberSaveable { mutableStateOf(false) }
    val now = remember(state.saved, state.recent) { Clock.System.now() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val submit: () -> Unit = {
        keyboard?.hide()
        focus.clearFocus()
        actions.onSearch()
    }
    val snackbar = remember { SnackbarHostState() }
    UndoSnackbars(state, actions, snackbar)

    if (state.needsYouTubeKey) {
        MissingKeyState(
            state.missingKeys,
            actions.onAddKey,
            actions.onHowToGet,
            modifier.background(MaterialTheme.colorScheme.background)
        )
        return
    }
    Box(modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
            Column(Modifier.padding(horizontal = spacing.screenHorizontal)) {
                FtSearchField(
                    state = query,
                    onSearch = submit,
                    placeholder = stringResource(R.string.search_placeholder),
                    clearDescription = stringResource(R.string.action_clear_search),
                    leading = { state.persona?.let { PersonaAvatar(name = it.name) } }
                )
                SegmentedTabs(
                    options = listOf(
                        stringResource(R.string.search_mode_ai),
                        stringResource(R.string.search_mode_classic)
                    ),
                    selectedIndex = if (state.isAi) 0 else 1,
                    onSelect = { actions.onModeChange(if (it == 0) SearchMode.Ai else SearchMode.Classic) },
                    modifier = Modifier.padding(top = spacing.md)
                )
                Row(
                    modifier = Modifier.padding(top = spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val codes = state.regions.map { it.code }
                    RegionChip(
                        regionCodes = codes,
                        onClick = { regionSheetOpen = true },
                        contentDescription = stringResource(
                            R.string.regions_chip_description,
                            regionSummary(codes, shown = codes.size)
                        )
                    )
                    if (state.isAi) ContentLanguagesChip(state.languages, onClick = { languageSheetOpen = true })
                    // AI search has no Videos / Shorts filter: Shorts are mixed in with the tag.
                    if (!state.isAi) {
                        ShortsFilter.entries.forEach { option ->
                            FtFilterChip(
                                text = stringResource(option.label),
                                selected = state.filter == option,
                                onClick = { actions.onFilterChange(option) }
                            )
                        }
                    }
                }
                if (state.isLimitReached) {
                    LimitBanner(
                        title = stringResource(R.string.limit_title),
                        message = stringResource(R.string.limit_message),
                        modifier = Modifier.padding(top = spacing.md)
                    )
                }
            }

            val saved = state.saved
            val error = state.error
            val recentActions = actions.copy(onRecentClick = {
                keyboard?.hide()
                focus.clearFocus()
                actions.onRecentClick(it)
            })
            if (state.isAi) {
                AiBody(state, actions, recentActions, now, Modifier.weight(1f).fillMaxWidth())
            } else {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        state.submittedQuery == null ->
                            RecentOrIdle(state.recent, recentActions)

                        saved == null && state.isLoading ->
                            CircularProgressIndicator(
                                Modifier.align(Alignment.Center),
                                color = MaterialTheme.colorScheme.primary
                            )

                        saved == null && error != null && error != AppError.QuotaExceeded -> {
                            ErrorEmptyState(
                                error = error,
                                onAddKey = actions.onAddKey,
                                retryLabel = stringResource(R.string.action_try_again),
                                onRetry = actions.onSearch
                            )
                        }

                        // Daily limit reached on a search that isn't saved: the banner explains why; this says what to do.
                        saved == null && error == AppError.QuotaExceeded ->
                            EmptyState(
                                title = stringResource(R.string.search_limit_unsaved_title),
                                message = stringResource(R.string.search_limit_unsaved_message),
                                icon = FocusTubeIcons.Clock
                            )

                        saved == null -> Unit

                        saved.videos.isEmpty() ->
                            EmptyState(
                                title = stringResource(R.string.search_empty_title),
                                message = stringResource(R.string.search_empty_message),
                                icon = FocusTubeIcons.Search
                            )

                        else ->
                            LazyColumn(contentPadding = PaddingValues(bottom = spacing.xxl)) {
                                item {
                                    StatusLine(
                                        text =
                                            pluralStringResource(
                                                R.plurals.search_results_saved,
                                                state.visibleVideos.size,
                                                state.visibleVideos.size,
                                                elapsedText(saved.savedAt, now)
                                            ),
                                        onRefresh = actions.onRefresh,
                                        refreshEnabled = state.canRefresh,
                                        refreshDescription = stringResource(R.string.action_refresh),
                                        modifier = Modifier.padding(start = spacing.screenHorizontal, end = spacing.xs)
                                    )
                                }
                                if (error != null && error != AppError.QuotaExceeded) {
                                    item {
                                        ErrorInfoBox(
                                            error = error,
                                            onAddKey = actions.onAddKey,
                                            modifier = Modifier.padding(
                                                horizontal = spacing.screenHorizontal,
                                                vertical = spacing.sm
                                            )
                                        )
                                    }
                                }
                                if (state.visibleVideos.isEmpty()) {
                                    item {
                                        Text(
                                            text = stringResource(
                                                if (state.filter ==
                                                    ShortsFilter.Shorts
                                                ) {
                                                    R.string.search_no_shorts
                                                } else {
                                                    R.string.search_no_videos
                                                }
                                            ),
                                            style = FocusTubeTheme.typography.body,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(spacing.screenHorizontal)
                                        )
                                    }
                                }
                                items(state.visibleVideos, key = { it.id }) { video ->
                                    VideoListItem(
                                        video = video,
                                        marks = state.marks,
                                        now = now,
                                        onOpen = { actions.onOpenVideo(video.id) },
                                        onToggleWatchLater = { actions.onToggleWatchLater(video.id) },
                                        showShortTag = state.filter == ShortsFilter.All
                                    )
                                }
                                if (saved.hasMore) {
                                    item {
                                        Box(
                                            Modifier.fillMaxWidth().padding(spacing.lg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (state.isLoadingMore) {
                                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                            } else {
                                                SecondaryButton(
                                                    text = stringResource(R.string.action_more_results),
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
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (regionSheetOpen) {
        RegionSheet(
            title = stringResource(R.string.regions_title),
            selected = state.regions,
            defaults = state.defaultRegions,
            onApply = {
                regionSheetOpen = false
                actions.onRegionsApply(it)
            },
            onDismiss = { regionSheetOpen = false }
        )
    }
    if (languageSheetOpen) {
        LanguageSheet(
            selected = state.languages,
            onApply = {
                languageSheetOpen = false
                actions.onLanguagesApply(it)
            },
            onDismiss = { languageSheetOpen = false }
        )
    }
}

/** AI search (11) under the toggle: no key, Recent AI searches, running, no matches, errors, or results. */
@Composable
private fun AiBody(
    state: SearchUiState,
    actions: SearchActions,
    recentActions: SearchActions,
    now: Instant,
    modifier: Modifier = Modifier
) {
    val saved = state.saved
    val error = state.error
    Box(modifier) {
        when {
            !state.hasKeys ->
                MissingKeyState(
                    state.missingKeys,
                    actions.onAddKey,
                    actions.onHowToGet,
                    onUseClassic = { actions.onModeChange(SearchMode.Classic) }
                )

            state.submittedQuery == null ->
                RecentOrIdle(
                    state.recent,
                    recentActions,
                    recentTitle = R.string.search_recent_ai,
                    idleTitle = R.string.search_ai_idle_title,
                    idleMessage = R.string.search_ai_idle_message
                )

            saved == null && state.isLoading -> AiSearching(state.aiProgress)

            saved == null && error == AppError.NoResults ->
                EmptyState(
                    title = stringResource(R.string.search_ai_no_matches_title),
                    message = stringResource(R.string.search_ai_no_matches_message),
                    icon = FocusTubeIcons.Search
                )

            saved == null && error == AppError.QuotaExceeded ->
                EmptyState(
                    title = stringResource(R.string.search_limit_unsaved_title),
                    message = stringResource(R.string.search_limit_unsaved_message),
                    icon = FocusTubeIcons.Clock
                )

            saved == null && error != null -> {
                ErrorEmptyState(
                    error = error,
                    onAddKey = actions.onAddKey,
                    retryLabel = stringResource(R.string.action_try_again),
                    onRetry = actions.onTryAgain
                )
            }

            saved == null -> Unit

            else -> AiResultsList(state, actions, now)
        }
    }
}

/** Undo snackbars: thumbs down / Never show channel, and Mark complete. */
@Composable
private fun UndoSnackbars(state: SearchUiState, actions: SearchActions, snackbar: SnackbarHostState) {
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
    val completedText = stringResource(R.string.marked_complete)
    LaunchedEffect(state.completeUndo) {
        state.completeUndo ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(completedText, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) actions.onUndoComplete() else actions.onCompleteUndoDismissed()
    }
}

@Composable
private fun RecentOrIdle(
    recent: List<RecentSearch>,
    actions: SearchActions,
    @StringRes recentTitle: Int = R.string.search_recent,
    @StringRes idleTitle: Int = R.string.search_idle_title,
    @StringRes idleMessage: Int = R.string.search_idle_message
) {
    if (recent.isEmpty()) {
        EmptyState(
            title = stringResource(idleTitle),
            message = stringResource(idleMessage),
            icon = FocusTubeIcons.Search
        )
        return
    }
    LazyColumn(contentPadding = PaddingValues(top = FocusTubeTheme.spacing.md)) {
        item {
            Text(
                text = stringResource(recentTitle).uppercase(),
                style = FocusTubeTheme.typography.mono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .padding(horizontal = FocusTubeTheme.spacing.screenHorizontal)
                        .semantics { heading() }
            )
            Spacer(Modifier.height(FocusTubeTheme.spacing.xs))
        }
        items(recent, key = { it.query.lowercase() }) { item ->
            RecentSearchRow(
                query = item.query,
                onClick = { actions.onRecentClick(item) },
                onRemove = { actions.onRecentRemove(item) }
            )
        }
    }
}

/** Label of each filter chip. */
private val ShortsFilter.label: Int
    get() = when (this) {
        ShortsFilter.All -> R.string.filter_all
        ShortsFilter.Videos -> R.string.filter_videos
        ShortsFilter.Shorts -> R.string.filter_shorts
    }
