package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.local.dao.SearchDao
import dev.aladins.focustube.data.local.dao.VideoDao
import dev.aladins.focustube.data.local.database.TransactionRunner
import dev.aladins.focustube.data.local.entity.SearchCacheEntity
import dev.aladins.focustube.data.local.entity.SearchResultEntity
import dev.aladins.focustube.data.mapper.toDomain
import dev.aladins.focustube.data.mapper.toEntity
import dev.aladins.focustube.data.mapper.toLevel
import dev.aladins.focustube.data.mapper.toRegions
import dev.aladins.focustube.data.mapper.toStored
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.openai.prompts.RankAnswer
import dev.aladins.focustube.data.remote.openai.prompts.RankSearchPrompt
import dev.aladins.focustube.data.remote.openai.prompts.TranslateQueryAnswer
import dev.aladins.focustube.data.remote.openai.prompts.TranslateQueryPrompt
import dev.aladins.focustube.data.remote.openai.prompts.toRanked
import dev.aladins.focustube.data.remote.youtube.YouTubeDataSource
import dev.aladins.focustube.data.settings.AppPreferences
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.domain.model.RecentSearch
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.SavedSearch
import dev.aladins.focustube.domain.model.SearchKey
import dev.aladins.focustube.domain.model.SearchMode
import dev.aladins.focustube.domain.model.SearchResult
import dev.aladins.focustube.domain.repository.SearchRepository
import dev.aladins.focustube.domain.usecase.nextStart
import dev.aladins.focustube.domain.usecase.orderRegions
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * Saved searches. Classic search, cache first. Page 1 is fetched only when nothing usable is saved for the key, or
 * on Refresh. Each page is one search.list call (100 units) for one region, plus one videos.list
 * call (1 unit) for the details. Page 1 uses the persona's first region; "More results" takes the
 * other regions in turn, then their next pages. Saves older than 30 days count as missing.
 * AI searches are gathered and ranked by `SearchAiUseCase` and stored here with [saveAi].
 */
@Singleton
class DefaultSearchRepository @Inject constructor(
    private val transaction: TransactionRunner,
    private val searchDao: SearchDao,
    private val videoDao: VideoDao,
    private val youTube: YouTubeDataSource,
    private val json: Json,
    private val clock: Clock,
    private val preferences: AppPreferences,
    private val openAi: OpenAiDataSource
) : SearchRepository {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observe(key: SearchKey): Flow<SavedSearch?> = searchDao.observeCache(
        key.personaId,
        key.normalizedQuery,
        key.mode.stored,
        key.regionsKey,
        key.languages.stored
    )
        .flatMapLatest { cache ->
            if (cache == null || cache.isStale()) {
                flowOf(null)
            } else {
                searchDao.observeResults(cache.id).map { rows ->
                    SavedSearch(
                        query = cache.query,
                        results = rows.map {
                            SearchResult(
                                it.video.toDomain(),
                                it.reason,
                                it.level.toLevel(),
                                it.isNewVoice,
                                it.contentChecked,
                                it.lang
                            )
                        },
                        savedAt = Instant.fromEpochMilliseconds(cache.createdAt),
                        hasMore = nextPage(cache) != null,
                        goalHash = cache.goalHash
                    )
                }
            }
        }

    override suspend fun search(key: SearchKey, refresh: Boolean): AppResult<Unit> {
        require(key.mode == SearchMode.Classic) { "AI searches go through SearchAiUseCase" }
        val existing = searchDao.getCache(
            key.personaId,
            key.normalizedQuery,
            key.mode.stored,
            key.regionsKey,
            key.languages.stored
        )
        val now = clock.now().toEpochMilliseconds()
        if (!refresh && existing != null && !existing.isStale()) {
            searchDao.touch(existing.id, now)
            return AppResult.Success(Unit)
        }

        val region = key.regions.first().code
        val page = fetchPage(key.query, region, pageToken = null)
        if (page is AppResult.Failure) return page
        val (videoIds, nextToken) = (page as AppResult.Success).value

        transaction {
            val cache =
                SearchCacheEntity(
                    id = existing?.id ?: 0,
                    personaId = key.personaId,
                    query = key.query.trim(),
                    queryNormalized = key.normalizedQuery,
                    mode = key.mode.stored,
                    regions = key.regionsKey,
                    regionOrder = key.regions.joinToString(",") { it.code },
                    pagesLoaded = 1,
                    pageTokens = encodeTokens(mapOf(region to nextToken)),
                    createdAt = now,
                    lastUsedAt = now
                )
            val cacheId = if (existing ==
                null
            ) {
                searchDao.insertCache(cache)
            } else {
                cache.id.also { searchDao.updateCache(cache) }
            }
            searchDao.replaceResults(
                cacheId,
                videoIds.mapIndexed { i, id ->
                    SearchResultEntity(cacheId, id, rank = i)
                }
            )
        }
        return AppResult.Success(Unit)
    }

    override suspend fun touch(key: SearchKey) {
        val cache =
            searchDao.getCache(
                key.personaId,
                key.normalizedQuery,
                key.mode.stored,
                key.regionsKey,
                key.languages.stored
            )
                ?: return
        searchDao.touch(cache.id, clock.now().toEpochMilliseconds())
    }

    override suspend fun saveAi(key: SearchKey, searched: List<Region>, goal: String?, results: List<RankedPick>) {
        val now = clock.now().toEpochMilliseconds()
        transaction {
            val existing = searchDao.getCache(
                key.personaId,
                key.normalizedQuery,
                key.mode.stored,
                key.regionsKey,
                key.languages.stored
            )
            val cache = SearchCacheEntity(
                id = existing?.id ?: 0,
                personaId = key.personaId,
                query = key.query.trim(),
                queryNormalized = key.normalizedQuery,
                mode = key.mode.stored,
                regions = key.regionsKey,
                regionOrder = searched.joinToString(",") { it.code },
                pagesLoaded = 1,
                pageTokens = encodeTokens(emptyMap()),
                createdAt = now,
                lastUsedAt = now,
                goalHash = goal?.takeIf { it.isNotBlank() }?.let(GoalHash::forGoal),
                languages = key.languages.stored
            )
            val cacheId = if (existing ==
                null
            ) {
                searchDao.insertCache(cache)
            } else {
                cache.id.also { searchDao.updateCache(cache) }
            }
            searchDao.replaceResults(
                cacheId,
                results.mapIndexed { i, r ->
                    SearchResultEntity(
                        cacheId,
                        r.candidate.video.id,
                        i,
                        r.reason,
                        r.level?.toStored(),
                        r.candidate.isSmallCreator,
                        lang = r.lang,
                        contentChecked = r.contentChecked
                    )
                }
            )
        }
        // The region turn moves on only now that results are saved (a failed search leaves it).
        if (key.regions.isNotEmpty()) {
            val start = preferences.searchRegionStart(key.personaId)
            preferences.setSearchRegionStart(key.personaId, nextStart(start, searched.size, key.regions.size))
        }
    }

    override fun goalHash(goal: String): String = GoalHash.forGoal(goal)

    override suspend fun searchOrder(personaId: Long, regions: List<Region>): List<Region> {
        if (regions.isEmpty()) return regions
        val before = searchDao.observeRecent(
            personaId,
            SearchMode.Ai.stored,
            1
        ).first().firstOrNull()?.regions?.toRegions().orEmpty()
        // Reading doesn't move the turn: saveAi does, once results are saved.
        return orderRegions(regions, before, preferences.searchRegionStart(personaId))
    }

    override suspend fun rankAi(
        query: String,
        goal: String?,
        feedback: FeedbackSummary,
        candidates: List<Candidate>,
        yours: Set<String>,
        limit: Int
    ): AppResult<List<RankedPick>> = when (
        val answer = openAi.chatJson(
            system = RankSearchPrompt.system(limit),
            user = RankSearchPrompt.user(query, goal, feedback, candidates, yours),
            deserializer = RankAnswer.serializer()
        )
    ) {
        is AppResult.Failure -> answer
        is AppResult.Success -> AppResult.Success(answer.value.toRanked(candidates, limit))
    }

    override suspend fun writeQuery(query: String, groups: List<LanguageGroup>): AppResult<Map<LanguageGroup, String>> {
        if (groups.isEmpty()) return AppResult.Success(emptyMap())
        return when (
            val answer = openAi.chatJson(
                system = TranslateQueryPrompt.SYSTEM,
                user = TranslateQueryPrompt.user(query, groups),
                deserializer = TranslateQueryAnswer.serializer()
            )
        ) {
            is AppResult.Failure -> answer
            is AppResult.Success -> AppResult.Success(answer.value.toQueries(query, groups))
        }
    }

    override fun observeMode(personaId: Long): Flow<SearchMode?> =
        preferences.searchMode(personaId).map { stored -> SearchMode.entries.firstOrNull { it.name == stored } }

    override suspend fun setMode(personaId: Long, mode: SearchMode) = preferences.setSearchMode(personaId, mode.name)

    override suspend fun loadMore(key: SearchKey): AppResult<Unit> {
        val cache =
            searchDao.getCache(
                key.personaId,
                key.normalizedQuery,
                key.mode.stored,
                key.regionsKey,
                key.languages.stored
            )
                ?: return search(key, refresh = false)
        val (region, token) = nextPage(cache) ?: return AppResult.Success(Unit)

        val page = fetchPage(cache.query, region, token)
        if (page is AppResult.Failure) return page
        val (videoIds, nextToken) = (page as AppResult.Success).value

        transaction {
            val known = searchDao.resultVideoIds(cache.id).toSet()
            val firstRank = searchDao.maxRank(cache.id) + 1
            val fresh = videoIds.filterNot { it in known }
            searchDao.insertResults(
                fresh.mapIndexed { i, id ->
                    SearchResultEntity(cache.id, id, rank = firstRank + i)
                }
            )
            val tokens = decodeTokens(cache.pageTokens).toMutableMap().apply { put(region, nextToken) }
            searchDao.updateCache(
                cache.copy(
                    pagesLoaded = cache.pagesLoaded + 1,
                    pageTokens = encodeTokens(tokens),
                    lastUsedAt = clock.now().toEpochMilliseconds()
                )
            )
        }
        return AppResult.Success(Unit)
    }

    override fun observeRecent(personaId: Long, mode: SearchMode): Flow<List<RecentSearch>> =
        searchDao.observeRecent(personaId, mode.stored, RECENT_LIMIT).map { rows ->
            rows.filterNot { it.isStale() }.map {
                // An AI search's region order lists only the regions it searched; its key has them all.
                val regions = if (mode == SearchMode.Ai) it.regions else it.regionOrder
                RecentSearch(
                    it.query,
                    regions.toRegions(),
                    Instant.fromEpochMilliseconds(it.lastUsedAt),
                    ContentLanguages.fromStored(it.languages)
                )
            }
        }

    override suspend fun remove(key: SearchKey) {
        val cache =
            searchDao.getCache(
                key.personaId,
                key.normalizedQuery,
                key.mode.stored,
                key.regionsKey,
                key.languages.stored
            )
                ?: return
        searchDao.deleteCache(cache.id)
    }

    override suspend fun removeStale() {
        val cutoff = (clock.now() - MAX_AGE).toEpochMilliseconds()
        transaction {
            searchDao.deleteOlderThan(cutoff)
            videoDao.deleteUnusedOlderThan(cutoff)
        }
    }

    /** search.list then videos.list; saves the details. Returns ids in order and the next token. */
    private suspend fun fetchPage(
        query: String,
        region: String,
        pageToken: String?
    ): AppResult<Pair<List<String>, String?>> {
        val search = youTube.search(query.trim(), region, pageToken)
        if (search is AppResult.Failure) return search
        val response = (search as AppResult.Success).value
        val ids = response.items.mapNotNull { it.id.videoId }.distinct()
        if (ids.isEmpty()) return AppResult.Success(emptyList<String>() to response.nextPageToken)

        val details = youTube.videos(ids)
        if (details is AppResult.Failure) return details
        val dtos = (details as AppResult.Success).value
        videoDao.upsertAll(dtos.map { it.toEntity(clock.now()) })
        // Keep YouTube's order; drop ids it returned no details for (removed or private).
        val withDetails = dtos.map { it.id }.toSet()
        return AppResult.Success(ids.filter { it in withDetails } to response.nextPageToken)
    }

    /**
     * The next page to load: regions not searched yet come first, in the persona's order, then
     * regions that still have a next page, in turn. Null when nothing is left.
     */
    private fun nextPage(cache: SearchCacheEntity): Pair<String, String?>? {
        val order = cache.regionOrder.split(",").filter { it.isNotBlank() }
        val tokens = decodeTokens(cache.pageTokens)
        order.firstOrNull { it !in tokens }?.let { return it to null }
        if (order.isEmpty()) return null
        val start = cache.pagesLoaded % order.size
        val rotated = order.drop(start) + order.take(start)
        return rotated.firstOrNull { tokens[it] != null }?.let { it to tokens[it] }
    }

    private fun SearchCacheEntity.isStale(): Boolean = clock.now() - Instant.fromEpochMilliseconds(createdAt) > MAX_AGE

    private fun encodeTokens(tokens: Map<String, String?>): String = json.encodeToString(tokens)

    private fun decodeTokens(stored: String): Map<String, String?> = runCatching {
        json.decodeFromString<Map<String, String?>>(stored)
    }.getOrDefault(emptyMap())

    private val SearchMode.stored: String get() = name.uppercase()

    private companion object {
        val MAX_AGE = 30.days
        const val RECENT_LIMIT = 10
    }
}
