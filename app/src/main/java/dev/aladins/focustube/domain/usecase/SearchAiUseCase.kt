package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.BuildStep
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.HideRule
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.SearchKey
import dev.aladins.focustube.domain.model.SearchMode
import dev.aladins.focustube.domain.repository.CandidateRepository
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.FeedbackRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.SearchRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A persona's AI search: where it is ([progress], null when idle), which search, and the last run's error. */
data class AiSearchState(val progress: BuildProgress? = null, val key: SearchKey? = null, val error: AppError? = null) {
    val isRunning: Boolean get() = progress != null
}

/**
 * AI search (ARCHITECTURE "AI search"): the query as typed in up to [REGIONS] regions in turn (v1.1:
 * with other content languages, once per language in its home countries and again written in each
 * non-English one, [PlanLanguageSearches]), the
 * persona's own uploads that mention every word, [FilterCandidatesUseCase] (hide all, keep
 * [KEEP] in YouTube's order, at least [SMALL_FLOOR] small creators), OpenAI ranks up to [RANKED] by
 * title, then (v1.1) all of them are judged by their content ([JudgeContentUseCase]; captions for
 * the top [CAPTIONS]) and the best [RESULTS] are kept, then one save. About 105 to 210 units and 1 +
 * 3 OpenAI calls; a saved copy reopens for free.
 *
 * Nothing is saved unless every step works, and zero matches are not saved (the old results stay).
 * When ranking fails after gathering, the candidates are kept per persona, query, regions and goal
 * so Try again costs 0 units. One search at a time per persona (a second one is ignored), in the
 * app scope, so leaving the tab doesn't lose it.
 */
@Singleton
class SearchAiUseCase @Inject constructor(
    private val personas: PersonaRepository,
    private val settings: SettingsRepository,
    private val checkQuota: CheckBuildQuotaUseCase,
    private val candidates: CandidateRepository,
    private val searches: SearchRepository,
    private val channels: ChannelRepository,
    private val ownMatches: OwnChannelMatchesUseCase,
    private val feedback: FeedbackRepository,
    private val observeHidden: ObserveHiddenForPersonaUseCase,
    private val filter: FilterCandidatesUseCase,
    private val judge: JudgeContentUseCase,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope
) : PersonaWork {
    private val states = MutableStateFlow<Map<Long, AiSearchState>>(emptyMap())
    private val locks = ConcurrentHashMap<Long, Mutex>()

    /** Candidates gathered by a search whose ranking failed: what to rank and the regions searched. */
    private data class Gathered(val candidates: List<Candidate>, val searched: List<Region>)

    private val waitingForRank = CandidateCache<Triple<String, String, String?>, Gathered>()

    fun observe(personaId: Long): Flow<AiSearchState> = states.map { it[personaId] ?: AiSearchState() }

    /** Forgets the persona's last error when [which] matches it (never while a search runs). */
    fun clearError(personaId: Long, which: (AppError) -> Boolean) = states.update { all ->
        val state = all[personaId]
        if (state != null && !state.isRunning && state.error?.let(which) == true) {
            all + (personaId to state.copy(error = null))
        } else {
            all
        }
    }

    /** Runs [invoke] in the app scope. */
    fun launch(key: SearchKey, refresh: Boolean) {
        appScope.launch { invoke(key, refresh) }
    }

    /**
     * Makes sure [key] (an AI search) has saved results: a saved copy is only marked used (0 cost)
     * unless [refresh]. A search already running for the persona makes this one a no-op.
     */
    suspend operator fun invoke(key: SearchKey, refresh: Boolean): AppResult<Unit> {
        require(key.mode == SearchMode.Ai)
        val lock = locks.getOrPut(key.personaId) { Mutex() }
        if (!refresh && searches.observe(key).first() != null) {
            searches.touch(key)
            // Reopened for free: an old error for this search no longer applies.
            if (!lock.isLocked) states.update { it - key.personaId }
            return AppResult.Success(Unit)
        }
        if (!lock.tryLock()) return AppResult.Success(Unit)
        return try {
            val progress =
                BuildProgressReporter(BuildProgress(BuildProgress.SEARCH, BuildStep.SearchingYouTube), clock) {
                    set(key, AiSearchState(progress = it, key = key))
                }
            val result = search(key, progress)
            set(key, AiSearchState(key = key, error = (result as? AppResult.Failure)?.error))
            result
        } finally {
            lock.unlock()
        }
    }

    @Suppress("ReturnCount")
    private suspend fun search(key: SearchKey, progress: BuildProgressReporter): AppResult<Unit> {
        val persona = personas.observe(key.personaId).first() ?: return AppResult.Failure(AppError.NotFound)
        if (!settings.observeHasKey(ApiKey.OpenAi).first()) return AppResult.Failure(AppError.NoOpenAiKey)
        if (key.query.isBlank()) return AppResult.Success(Unit)
        val goal = persona.goal?.takeIf { it.isNotBlank() }
        val cacheKey =
            Triple(key.normalizedQuery, key.regionsKey + "|" + key.languages.stored, goal?.let(searches::goalHash))
        val gathered =
            waitingForRank.get(key.personaId, cacheKey)
                ?: when (val result = gather(key, progress)) {
                    is AppResult.Failure -> return result
                    is AppResult.Success -> result.value
                }
        if (gathered.candidates.isEmpty()) return AppResult.Failure(AppError.NoResults)

        progress.step(BuildStep.ChoosingByTitle)
        val yours = channels.observeFollowedIds(key.personaId).first()
        val summary = if (goal != null) feedback.summary(key.personaId) else FeedbackSummary()
        val ranked =
            when (val result = searches.rankAi(key.query, goal, summary, gathered.candidates, yours, RANKED)) {
                is AppResult.Failure -> {
                    waitingForRank.put(key.personaId, cacheKey, gathered)
                    return result
                }

                is AppResult.Success -> result.value
            }
        waitingForRank.clear(key.personaId)
        // No usable match: nothing saved, the old results (if any) stay.
        if (ranked.isEmpty()) return AppResult.Failure(AppError.NoResults)
        progress.step(BuildStep.ReadingCaptions, total = minOf(CAPTIONS, ranked.size))
        val reading = judge.read(ranked.map { it.candidate.video }, CAPTIONS) { done, total, paused ->
            progress.reading(done, total, paused)
        }
        progress.step(BuildStep.JudgingContent)
        val context = JudgeContext.Search(key.query, goal)
        val verdicts =
            judge.judge(key.personaId, context, summary, ranked.map { it.candidate }, reading) { done, total ->
                progress.count(done, total)
            }
        val kept = JudgeContentUseCase.merge(ranked, verdicts, reading, key.languages).take(RESULTS)
        // Everything judged under 40: nothing saved, the old results (if any) stay.
        if (kept.isEmpty()) return AppResult.Failure(AppError.NoResults)
        searches.saveAi(key, gathered.searched, goal, kept)
        return AppResult.Success(Unit)
    }

    /** Pre-check, the searches (interleaved by region), own-channel matches, details and the filter. */
    @Suppress("ReturnCount")
    private suspend fun gather(key: SearchKey, progress: BuildProgressReporter): AppResult<Gathered> {
        checkQuota(minUnits(key.languages))?.let { return AppResult.Failure(it) }
        // Other languages: the query also written in each (1 OpenAI call); if that fails, as typed only.
        val written =
            (searches.writeQuery(key.query, PlanLanguageSearches.writtenGroups(key.languages)) as? AppResult.Success)
                ?.value
                .orEmpty()
        // English only: the query in 2 of the persona's regions; otherwise once per language (at most 3), plus written.
        val plan =
            PlanLanguageSearches.aiSearch(
                key.query,
                key.languages,
                searches.searchOrder(key.personaId, key.regions),
                REGIONS,
                written
            )
        progress.step(BuildStep.SearchingYouTube, total = plan.searches.size)
        val perRegion = mutableListOf<List<String>>()
        for (search in plan.searches) {
            when (val result = candidates.search(listOf(search))) {
                is AppResult.Failure -> return result
                is AppResult.Success -> perRegion += result.value
            }
            progress.count(perRegion.size, plan.searches.size)
        }
        progress.step(BuildStep.CheckingChannels)
        // First of each region, then the second..., keeping YouTube's relevance order.
        val found = (
            0 until (
                perRegion.maxOfOrNull {
                    it.size
                } ?: 0
                )
            ).flatMap { i -> perRegion.mapNotNull { it.getOrNull(i) } }
        val own = ownMatches(key.personaId, key.query)
        val hidden = observeHidden(key.personaId).first()
        val details =
            when (
                val result = candidates.details(
                    filter.byId(
                        found,
                        hidden,
                        HideRule.HideAll,
                        own.map {
                            it.video.id
                        }.toSet()
                    )
                )
            ) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.value
            }
        val now = clock.now()
        val fromSearch = filter(details, hidden, rules(key.regions, key.languages, KEEP, SMALL_FLOOR, now))
        val fromOwn = filter(own, hidden, rules(key.regions, key.languages, OwnChannelMatchesUseCase.MAX, 0, now))
        return AppResult.Success(Gathered(fromSearch + fromOwn, plan.personaRegions))
    }

    private fun rules(
        regions: List<Region>,
        languages: ContentLanguages,
        keep: Int,
        floor: Int,
        now: kotlin.time.Instant
    ) = FilterCandidatesUseCase.Rules(
        hideRule = HideRule.HideAll,
        regions = regions,
        extraCountries = PlanLanguageSearches.extraCountries(languages),
        languages = languages,
        keep = keep,
        smallCreatorFloor = floor,
        now = now,
        order = FilterCandidatesUseCase.CandidateOrder.AsGathered
    )

    private fun set(key: SearchKey, state: AiSearchState) = states.update { it + (key.personaId to state) }

    companion object {
        /** Regions searched per AI search (one `search.list` each). */
        const val REGIONS = 2

        /** Search results kept for ranking, and small creators among them when there are that many. */
        const val KEEP = 40
        const val SMALL_FLOOR = 8

        /** Results OpenAI ranks by title at most, all of them then judged by content. */
        const val RANKED = 20

        /** Of those, the top this many get captions (the rest: descriptions), within the caption budget. */
        const val CAPTIONS = 15

        /** Results kept after judging. */
        const val RESULTS = 15

        /** An AI search doesn't start with less than this left today (it spends 105 to 210). */
        const val MIN_UNITS = 220L

        /** v1.1: an AI search in other languages needs 105 units per search. */
        const val UNITS_PER_LANGUAGE = 105L

        /**
         * Units an AI search needs before it starts: [MIN_UNITS] for English only, else 105 per
         * search (the query as typed per language, plus written in each non-English one).
         */
        fun minUnits(languages: ContentLanguages): Long = if (languages.isEnglishOnly) {
            MIN_UNITS
        } else {
            val searches =
                PlanLanguageSearches.aiSearchGroups(languages).size + PlanLanguageSearches.writtenGroups(languages).size
            UNITS_PER_LANGUAGE * searches
        }
    }

    override val nestingOrder = PersonaWork.SEARCH

    override suspend fun <T> whileIdle(personaId: Long, block: suspend () -> T): T =
        locks.getOrPut(personaId) { Mutex() }.withLock { block() }

    override fun forget(personaId: Long) {
        states.update { it - personaId }
        waitingForRank.clear(personaId)
        locks.remove(personaId)
    }
}
