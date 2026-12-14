package dev.aladins.focustube.feature.search

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.Persona
import dev.aladins.focustube.domain.model.QuotaStatus
import dev.aladins.focustube.domain.model.RecentSearch
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.SavedSearch
import dev.aladins.focustube.domain.model.SearchMode
import dev.aladins.focustube.domain.model.SearchResult
import dev.aladins.focustube.domain.model.ShortsFilter
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.usecase.LibraryMarks

/** Everything AI search (11) and Classic search (12) show. */
data class SearchUiState(
    val persona: Persona? = null,
    /** AI or Classic (the toggle), remembered per persona. */
    val mode: SearchMode = SearchMode.Classic,
    /**
     * Keys this mode needs that aren't there (Classic: YouTube; AI: both). Without YouTube the
     * missing-key screen (19) replaces the tab; without only OpenAI it replaces AI results.
     */
    val missingKeys: List<ApiKey> = emptyList(),
    /** The persona's regions (the chip and the region sheet). */
    val regions: List<Region> = emptyList(),
    /** v1.1: the content languages AI search uses (the language chip). */
    val languages: ContentLanguages = ContentLanguages.ENGLISH,
    val defaultRegions: List<Region> = Region.Defaults,
    val filter: ShortsFilter = ShortsFilter.All,
    /** Null until a search is made (then Recent shows instead of results). */
    val submittedQuery: String? = null,
    val saved: SavedSearch? = null,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    /** The last request's error; saved results stay visible alongside it. */
    val error: AppError? = null,
    val quota: QuotaStatus? = null,
    /** Saved searches of this mode with the current regions, most recently used first. */
    val recent: List<RecentSearch> = emptyList(),
    /** Watch later ids and watch progress (bookmarks and progress bars on rows). */
    val marks: LibraryMarks = LibraryMarks(),
    /** AI search: the step running for this search (status line), or null. */
    val aiProgress: BuildProgress? = null,
    /** AI search: saved results minus what the persona hid since (watched, completed, thumbs down, hidden channels). */
    val aiResults: List<SearchResult> = emptyList(),
    /** AI search: the persona's channels ("Your channel" tag, "In My channels" in the sheet). */
    val followedChannelIds: Set<String> = emptySet(),
    /** AI search: the saved results were ranked for another goal (or none). */
    val goalChanged: Boolean = false,
    /** Thumbs down or Never show channel to undo (snackbar). */
    val undo: PickUndo? = null,
    /** A Mark complete to undo (snackbar). */
    val completeUndo: Video? = null
) {
    val isAi: Boolean get() = mode == SearchMode.Ai

    val hasKeys: Boolean get() = missingKeys.isEmpty()

    /** No YouTube key: neither mode can search, so screen 19 covers the whole tab. */
    val needsYouTubeKey: Boolean get() = ApiKey.YouTube in missingKeys

    /** "Not for my goal" is offered only in personas with a goal. */
    val hasGoal: Boolean get() = !persona?.goal.isNullOrBlank()

    /** Saved results after the All / Videos / Shorts filter (filtering costs nothing). */
    val visibleVideos: List<Video> get() = saved?.let { filter.apply(it.videos) }.orEmpty()

    /** YouTube's daily limit is reached: show the banner, disable Refresh and More results. */
    val isLimitReached: Boolean get() = quota?.isExhausted == true || error == AppError.QuotaExceeded

    val canRefresh: Boolean get() = saved != null && !isLoading && !isLimitReached && hasKeys

    val canLoadMore: Boolean get() = !isAi && saved?.hasMore == true && !isLoadingMore && !isLimitReached
}
