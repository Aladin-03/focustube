package dev.aladins.focustube.feature.picks

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.Video
import kotlin.time.Instant

/** The Picks tab's two views (SegmentedTabs). */
enum class PicksView { ForYou, Roadmap }

/**
 * Picks tab (05 For you, 06 no goal, 19 no key; Roadmap is 6.1). [picks] are the visible picks of
 * the pages reached; [hasBatch] false means no Refresh yet ("Find picks for your goal").
 */
data class PicksUiState(
    val isLoading: Boolean = true,
    val personaId: Long = 0,
    val goal: String? = null,
    /** Keys this tab needs that aren't there (YouTube first); not empty: screen 19 replaces both views. */
    val missingKeys: List<ApiKey> = emptyList(),
    val view: PicksView = PicksView.ForYou,
    val regions: List<Region> = emptyList(),
    /** v1.1: the content languages For you shows (each choice keeps its own batch). */
    val languages: ContentLanguages = ContentLanguages.ENGLISH,
    val defaultRegions: List<Region> = Region.Defaults,
    val hasBatch: Boolean = false,
    val savedAt: Instant? = null,
    val picks: List<Pick> = emptyList(),
    val hasMore: Boolean = false,
    val isBatchUsedUp: Boolean = false,
    /** The goal changed since the batch was made: "Your goal changed. Refresh for new picks." */
    val isGoalChanged: Boolean = false,
    val isRefreshing: Boolean = false,
    /** v1.1: where the running Refresh or Show more is; [isShowingMore] for Show more. */
    val progress: BuildProgress? = null,
    val isShowingMore: Boolean = false,
    /** The last Refresh's error (not the daily limit, which shows [isLimitReached]). */
    val error: AppError? = null,
    val isLimitReached: Boolean = false,
    val watchLaterIds: Set<String> = emptySet(),
    val thumbs: Map<String, Thumb> = emptyMap(),
    val followedChannelIds: Set<String> = emptySet(),
    val undo: PickUndo? = null
) {
    val hasKeys: Boolean get() = missingKeys.isEmpty()

    /** A persona without a goal sees screen 06 and no tabs. */
    val hasGoal: Boolean get() = !goal.isNullOrBlank()

    /** Refresh (and Find picks) can run now. */
    val canRefresh: Boolean get() = hasKeys && !isRefreshing && !isLimitReached
}
