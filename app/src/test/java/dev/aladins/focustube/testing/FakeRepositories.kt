package dev.aladins.focustube.testing

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.local.entity.VideoEntity
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.KeyCheck
import dev.aladins.focustube.domain.model.KeySource
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.QuotaStatus
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.domain.model.RecentSearch
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.SavedSearch
import dev.aladins.focustube.domain.model.SearchKey
import dev.aladins.focustube.domain.model.SearchMode
import dev.aladins.focustube.domain.model.SearchResult
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.SearchRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.repository.VideoRepository
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Settings in memory: default regions, both keys and their checks, collapsed feed sections per persona. */
class FakeSettingsRepository(initial: List<Region> = Region.Defaults) : SettingsRepository {
    private val regions = MutableStateFlow(initial)
    val collapsed = MutableStateFlow<Map<Long, Set<FeedSection>>>(emptyMap())

    override fun observeDefaultRegions(): Flow<List<Region>> = regions

    override suspend fun setDefaultRegions(regions: List<Region>) {
        this.regions.value = regions
    }

    val openAiKey = MutableStateFlow<String?>(null)

    /** Starts with a key, as tabs did before keys were the user's own; tests of the no-key states clear it. */
    val youTubeKey = MutableStateFlow<String?>("test-youtube-key")
    val developerKey = MutableStateFlow(false)
    var keyTestResult: AppResult<Unit> = AppResult.Success(Unit)
    val checks = MutableStateFlow<Map<ApiKey, KeyCheck>>(emptyMap())
    val introSeen = MutableStateFlow(false)
    val tested = mutableListOf<ApiKey>()

    private fun flowOf(key: ApiKey) = if (key == ApiKey.YouTube) youTubeKey else openAiKey

    override fun observeKeySource(key: ApiKey): Flow<KeySource> = combine(flowOf(key), developerKey) { saved, dev ->
        when {
            saved != null -> KeySource.Saved
            key == ApiKey.YouTube && dev -> KeySource.Developer
            else -> KeySource.None
        }
    }

    override fun observeKeyCheck(key: ApiKey): Flow<KeyCheck> = checks.map { it[key] ?: KeyCheck.NotTested }

    override suspend fun saveAndTestKey(key: ApiKey, value: String) {
        if (value.isBlank()) return
        flowOf(key).value = value.trim()
        testKey(key)
    }

    override suspend fun testKey(key: ApiKey) {
        tested += key
        val result = if (flowOf(key).value == null && !(key == ApiKey.YouTube && developerKey.value)) {
            AppResult.Failure(if (key == ApiKey.YouTube) AppError.NoYouTubeKey else AppError.NoOpenAiKey)
        } else {
            keyTestResult
        }
        checks.update {
            it + (key to if (result is AppResult.Failure) KeyCheck.Failed(result.error) else KeyCheck.Works)
        }
    }

    override suspend fun removeKey(key: ApiKey) {
        flowOf(key).value = null
        if (key == ApiKey.YouTube) developerKey.value = false
        checks.update { it + (key to KeyCheck.NotTested) }
    }

    override fun observeKeysIntroSeen(): Flow<Boolean> = introSeen

    override suspend fun setKeysIntroSeen() {
        introSeen.value = true
    }

    override fun observeCollapsedSections(personaId: Long): Flow<Set<FeedSection>> =
        collapsed.map { it[personaId].orEmpty() }

    val chaptersCollapsed = MutableStateFlow(false)

    override fun observeChaptersCollapsed(): Flow<Boolean> = chaptersCollapsed

    override suspend fun setChaptersCollapsed(collapsed: Boolean) {
        chaptersCollapsed.value = collapsed
    }

    override suspend fun setSectionCollapsed(personaId: Long, section: FeedSection, collapsed: Boolean) =
        this.collapsed.update { m ->
            val now = m[personaId].orEmpty()
            m + (personaId to if (collapsed) now + section else now - section)
        }
}

/** Quota status the test sets directly. */
class FakeQuotaRepository(used: Long = 0) : QuotaRepository {
    val status = MutableStateFlow(
        QuotaStatus(
            used,
            10_000,
            Instant.fromEpochMilliseconds(0),
            isExhausted =
                used >= 10_000
        )
    )

    fun exhaust() = status.update { it.copy(usedToday = 10_000, isExhausted = true) }

    override fun observeToday(): Flow<QuotaStatus> = status
}

/**
 * Search repository the test scripts: [results] are what a fetch "finds", [nextResult] is what
 * search/loadMore return. Records every call.
 */
class FakeSearchRepository : SearchRepository {
    private val saved = MutableStateFlow<Map<SearchKey, SavedSearch>>(emptyMap())
    val searchCalls = mutableListOf<Pair<SearchKey, Boolean>>()
    val loadMoreCalls = mutableListOf<SearchKey>()
    val removed = mutableListOf<SearchKey>()
    var results: List<Video> = emptyList()
    var nextResult: AppResult<Unit> = AppResult.Success(Unit)
    var recent = MutableStateFlow<List<RecentSearch>>(emptyList())

    /** Saved searches are matched like the real cache key. */
    private fun SearchKey.id() = SearchKey(personaId, normalizedQuery, mode, regions.sortedBy { it.code })

    fun save(key: SearchKey, videos: List<Video>, hasMore: Boolean = false) = saved.update {
        it +
            (
                key.id() to
                    SavedSearch(
                        key.query,
                        videos.map { v ->
                            SearchResult(v)
                        },
                        Instant.fromEpochMilliseconds(0),
                        hasMore
                    )
                )
    }

    val modes = MutableStateFlow<Map<Long, SearchMode>>(emptyMap())

    override suspend fun touch(key: SearchKey) = Unit

    override suspend fun saveAi(key: SearchKey, searched: List<Region>, goal: String?, results: List<RankedPick>) =
        saved.update {
            it +
                (
                    key.id() to
                        SavedSearch(
                            key.query,
                            results.map { r ->
                                SearchResult(r.candidate.video, r.reason, r.level)
                            },
                            Instant.fromEpochMilliseconds(0),
                            false
                        )
                    )
        }

    override fun goalHash(goal: String): String = "goal:" + goal.trim().lowercase()

    override suspend fun searchOrder(personaId: Long, regions: List<Region>): List<Region> = regions

    override suspend fun rankAi(
        query: String,
        goal: String?,
        feedback: FeedbackSummary,
        candidates: List<Candidate>,
        yours: Set<String>,
        limit: Int
    ): AppResult<List<RankedPick>> = AppResult.Failure(AppError.Unknown)

    override suspend fun writeQuery(query: String, groups: List<LanguageGroup>): AppResult<Map<LanguageGroup, String>> =
        AppResult.Success(emptyMap())

    override fun observeMode(personaId: Long): Flow<SearchMode?> = modes.map { it[personaId] }

    override suspend fun setMode(personaId: Long, mode: SearchMode) = modes.update { it + (personaId to mode) }

    override fun observe(key: SearchKey): Flow<SavedSearch?> = saved.map { it[key.id()] }

    override suspend fun search(key: SearchKey, refresh: Boolean): AppResult<Unit> {
        searchCalls += key to refresh
        if (nextResult is AppResult.Success && (refresh || key.id() !in saved.value)) save(key, results)
        return nextResult
    }

    override suspend fun loadMore(key: SearchKey): AppResult<Unit> {
        loadMoreCalls += key
        return nextResult
    }

    override fun observeRecent(personaId: Long, mode: SearchMode): Flow<List<RecentSearch>> = recent

    override suspend fun remove(key: SearchKey) {
        removed += key
    }

    override suspend fun removeStale() = Unit
}

/** Video repository over a map; [fetchCalls] counts fetches of missing videos. */
class FakeVideoRepository(initial: Map<String, Video> = emptyMap()) : VideoRepository {
    val videos = MutableStateFlow(initial)
    var fetchCalls = 0
    var fetchResult: AppResult<Unit> = AppResult.Success(Unit)

    override fun observe(id: String): Flow<Video?> = videos.map { it[id] }

    override suspend fun fetchIfMissing(id: String): AppResult<Unit> {
        if (id in videos.value) return AppResult.Success(Unit)
        fetchCalls++
        return fetchResult
    }

    var refreshCalls = 0

    override suspend fun refreshStaleSavedVideos(): AppResult<Unit> {
        refreshCalls++
        return AppResult.Success(Unit)
    }
}

/** A test video. */
fun video(id: String, isShort: Boolean = false) = Video(
    id = id,
    title = "Video $id",
    channelId = "channel-1",
    channelTitle = "Fingerstyle Fred",
    durationSeconds = if (isShort) 45 else 664,
    publishedAt = Instant.parse("2026-11-01T10:00:00Z"),
    viewCount = 84_000,
    isShort = isShort,
    description = "About $id",
    thumbnailUrl = null
)

/** A test video row as Room stores it. */
fun videoEntity(id: String, channelId: String = "channel-1", publishedAt: Long = 0, durationSec: Long = 664) =
    VideoEntity(
        id,
        "Video $id",
        channelId,
        "Fingerstyle Fred",
        durationSec,
        publishedAt,
        84_000,
        false,
        "About $id",
        null,
        1_000
    )
