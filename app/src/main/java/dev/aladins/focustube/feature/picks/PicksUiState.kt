package dev.aladins.focustube.feature.picks

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.Video
import kotlin.time.Instant

/** The Picks tab's two views (SegmentedTabs). */
enum class PicksView { ForYou, Roadmap }

/** What Undo on the Picks snackbar puts back. */
sealed interface PicksUndo {
    /** A thumbs down (or "Not for my goal"); [before] is the thumb the video had. */
    data class ThumbDown(val video: Video, val before: Thumb?) : PicksUndo

    /** "Never show [channel]". */
    data class HiddenChannel(val channelId: String, val channelTitle: String) : PicksUndo
}

/**
 * Picks tab (05 For you, 06 no goal, 19 no key; Roadmap is 6.1). [picks] are the visible picks of
 * the pages reached; [hasBatch] false means no Refresh yet ("Find picks for your goal").
 */
data class PicksUiState(
    val isLoading: Boolean = true,
    val personaId: Long = 0,
    val goal: String? = null,
    val hasKey: Boolean = true,
    val view: PicksView = PicksView.ForYou,
    val regions: List<Region> = emptyList(),
    val defaultRegions: List<Region> = Region.Defaults,
    val hasBatch: Boolean = false,
    val savedAt: Instant? = null,
    val picks: List<Pick> = emptyList(),
    val hasMore: Boolean = false,
    val isBatchUsedUp: Boolean = false,
    /** The goal changed since the batch was made: "Your goal changed. Refresh for new picks." */
    val isGoalChanged: Boolean = false,
    val isRefreshing: Boolean = false,
    /** The last Refresh's error (not the daily limit, which shows [isLimitReached]). */
    val error: AppError? = null,
    val isLimitReached: Boolean = false,
    val watchLaterIds: Set<String> = emptySet(),
    val thumbs: Map<String, Thumb> = emptyMap(),
    val followedChannelIds: Set<String> = emptySet(),
    val undo: PicksUndo? = null
) {
    /** A persona without a goal sees screen 06 and no tabs. */
    val hasGoal: Boolean get() = !goal.isNullOrBlank()

    /** Refresh (and Find picks) can run now. */
    val canRefresh: Boolean get() = hasKey && !isRefreshing && !isLimitReached
}
