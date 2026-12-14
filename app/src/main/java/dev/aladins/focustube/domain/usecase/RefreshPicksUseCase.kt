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
import dev.aladins.focustube.domain.model.LanguageView
import dev.aladins.focustube.domain.model.PICKS_PER_PAGE
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.PickBatch
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.CandidateRepository
import dev.aladins.focustube.domain.repository.FeedbackRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.PicksRepository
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

/**
 * A persona's For you Refresh or Show more: running or not, where it is ([progress], null when idle;
 * [isShowMore] for Show more), and the last run's error (null after a success).
 */
data class PicksRefreshState(
    val isRunning: Boolean = false,
    val error: AppError? = null,
    val progress: BuildProgress? = null,
    val isShowMore: Boolean = false
)

/**
 * One For you Refresh (ARCHITECTURE "Picks: For you"): new search phrases (OpenAI), 4 searches with
 * the persona's regions rotated (v1.1: shared out across the persona's chosen content languages,
 * [PlanLanguageSearches]), the persona's best-scored own uploads, [FilterCandidatesUseCase],
 * ranking by title (OpenAI), a first [ApplyNewVoiceQuotaUseCase] pass, then (v1.1) the first [JUDGED]
 * are judged by their content ([JudgeContentUseCase]; captions for the first [CAPTIONS]; a thin
 * page 1 is topped up with weak fits), New voice again on the judged order, then one save (per
 * language choice). About 408 units and 4 to 5 OpenAI calls. [showMore]
 * judges the next page's picks the same way (0 units) under the same lock and state.
 *
 * Nothing is saved unless every step works, so a failed run leaves the old batch as it was. It
 * refuses to start without a key, or with less than [MIN_UNITS] left today. When ranking fails
 * after the searches, the filtered candidates are kept in memory (per persona, goal and regions)
 * so Try again only ranks (0 units). One run per persona at a time; it runs in the app scope, so
 * leaving the screen never wastes the units already spent.
 */
@Singleton
class RefreshPicksUseCase @Inject constructor(
    private val personas: PersonaRepository,
    private val settings: SettingsRepository,
    private val checkQuota: CheckBuildQuotaUseCase,
    private val ownChannelCandidates: OwnChannelCandidatesUseCase,
    private val candidates: CandidateRepository,
    private val picks: PicksRepository,
    private val feedback: FeedbackRepository,
    private val observeHidden: ObserveHiddenForPersonaUseCase,
    private val filter: FilterCandidatesUseCase,
    private val applyNewVoice: ApplyNewVoiceQuotaUseCase,
    private val judge: JudgeContentUseCase,
    private val buildList: BuildPicksListUseCase,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope
) : PersonaWork {
    private val states = MutableStateFlow<Map<Long, PicksRefreshState>>(emptyMap())
    private val locks = ConcurrentHashMap<Long, Mutex>()

    /** Candidates gathered by a run whose ranking failed, and how many searches used the persona's regions. */
    private data class Gathered(
        val goalHash: String,
        val regions: List<Region>,
        val phrases: List<String>,
        val candidates: List<Candidate>,
        val personaRegionSearches: Int
    )

    private val waitingForRank = CandidateCache<Triple<String, List<Region>, ContentLanguages>, Gathered>()

    fun observe(personaId: Long): Flow<PicksRefreshState> = states.map { it[personaId] ?: PicksRefreshState() }

    /** Runs a Refresh in the app scope. */
    fun launch(personaId: Long) {
        appScope.launch { invoke(personaId) }
    }

    suspend operator fun invoke(personaId: Long): AppResult<Unit> = locks.getOrPut(personaId) { Mutex() }.withLock {
        val start = BuildProgress(BuildProgress.FOR_YOU, BuildStep.WritingSearches)
        val result = refresh(personaId, reporter(personaId, start, isShowMore = false))
        states.update { it + (personaId to PicksRefreshState(error = (result as? AppResult.Failure)?.error)) }
        result
    }

    /** Runs [showMore] in the app scope (a run already going for the persona makes it wait its turn). */
    fun launchShowMore(personaId: Long, batchId: Long) {
        appScope.launch { showMore(personaId, batchId) }
    }

    /**
     * Show more (0 units): judges the picks of the next page of batch [batchId] that weren't judged
     * yet (up to [PICKS_PER_PAGE], captions within the budget), reorders and re-quotas only the pages
     * not shown yet (dropped picks leave the batch), then shows one more page. Judging never fails it.
     */
    suspend fun showMore(personaId: Long, batchId: Long) = locks.getOrPut(personaId) { Mutex() }.withLock {
        try {
            val start = BuildProgress(BuildProgress.SHOW_MORE, BuildStep.ReadingCaptions)
            judgeNextPage(personaId, batchId, reporter(personaId, start, isShowMore = true))
        } finally {
            states.update { it + (personaId to PicksRefreshState()) }
        }
    }

    private suspend fun judgeNextPage(personaId: Long, batchId: Long, progress: BuildProgressReporter) {
        val batch = picks.batch(batchId)?.takeIf { it.personaId == personaId } ?: return
        val shown = picks.observePagesShown(personaId, batchId).first()
        if (shown >= batch.pageCount) return
        val goal = personas.observe(personaId).first()?.goal?.takeIf { it.isNotBlank() }
        val hidden = observeHidden(personaId).first()
        val rest = batch.picks.filter { it.page >= shown }.sortedBy { it.rank }
        val fresh =
            rest.filter { it.contentChecked == null && !hidden.hides(it.video, HideRule.HideAll) }
                .take(PICKS_PER_PAGE).map { it.video.id }.toSet()
        if (goal != null && fresh.isNotEmpty()) {
            val candidates = candidates.saved(rest.map { it.video }).associateBy { it.video.id }
            val ranked =
                rest.map { RankedPick(candidates.getValue(it.video.id), it.reason, it.level, it.contentChecked) }
            // Judge the fresh ones plus those judged (or tried) at Refresh, whose scores are saved.
            val (toJudge, later) = ranked.partition { it.contentChecked != null || it.candidate.video.id in fresh }
            val context = JudgeContext.ForYou(goal)
            val judged =
                judgeRanked(personaId, context, toJudge, fresh.size, batch.languages, progress, freshFirst = fresh)
            val firstRank = batch.picks.filter { it.page < shown }.maxOfOrNull { it.rank + 1 } ?: 0
            val placed = applyNewVoice(judged + later, canMoveUp = ::wasJudged)
            picks.replacePages(
                batchId,
                fromPage = shown,
                placed.mapIndexed { i, p -> p.toPick(rank = firstRank + i, page = shown + p.page) }
            )
        }
        // The next page with something visible on it (hidden picks leave gaps).
        val updated = picks.batch(batchId) ?: return
        picks.setPagesShown(personaId, batchId, buildList.nextPagesShown(updated, hidden, shown))
    }

    /**
     * Reads captions for the first [captions] of [ranked] ([freshFirst] before the rest), judges them
     * all, merges (videos in a language not in [languages] are dropped). With [topUpTo], fewer
     * passing picks than that are topped up with the best weak fits, after the passing ones (never
     * clickbait).
     */
    private suspend fun judgeRanked(
        personaId: Long,
        context: JudgeContext,
        ranked: List<RankedPick>,
        captions: Int,
        languages: ContentLanguages,
        progress: BuildProgressReporter,
        freshFirst: Set<String> = emptySet(),
        topUpTo: Int = 0
    ): List<RankedPick> {
        val videos = ranked.map { it.candidate.video }.sortedByDescending { it.id in freshFirst }
        progress.step(BuildStep.ReadingCaptions, total = minOf(captions, videos.size))
        val reading = judge.read(videos, captions) { done, total, paused -> progress.reading(done, total, paused) }
        progress.step(BuildStep.JudgingContent)
        val summary = feedback.summary(personaId)
        val verdicts =
            judge.judge(personaId, context, summary, ranked.map { it.candidate }, reading) { done, groups ->
                progress.count(done, groups)
            }
        val merged = JudgeContentUseCase.merge(ranked, verdicts, reading, languages)
        val (passed, unjudged) = merged.partition { it.contentChecked == true }
        val short = topUpTo - passed.size
        if (short <= 0) return merged
        val weak = JudgeContentUseCase.weakFits(ranked, verdicts, reading, languages).take(short)
        return JudgeContentUseCase.confirmedFirst(passed + weak + unjudged, languages)
    }

    private fun reporter(personaId: Long, start: BuildProgress, isShowMore: Boolean) =
        BuildProgressReporter(start, clock) { p ->
            val state = PicksRefreshState(isRunning = true, progress = p, isShowMore = isShowMore)
            states.update { it + (personaId to state) }
        }

    /** After judging, only judged picks (or ones tried) may be moved up a page by the New voice quota. */
    private fun wasJudged(pick: RankedPick) = pick.contentChecked != null

    private fun ApplyNewVoiceQuotaUseCase.Placed.toPick(rank: Int, page: Int) =
        Pick(pick.candidate.video, rank, page, pick.reason, pick.level, isNewVoice, pick.contentChecked, pick.lang)

    @Suppress("ReturnCount")
    private suspend fun refresh(personaId: Long, progress: BuildProgressReporter): AppResult<Unit> {
        val persona = personas.observe(personaId).first() ?: return AppResult.Failure(AppError.NotFound)
        val goal = persona.goal?.takeIf { it.isNotBlank() } ?: return AppResult.Failure(AppError.Unknown)
        if (!settings.observeHasKey(ApiKey.OpenAi).first()) return AppResult.Failure(AppError.NoOpenAiKey)
        val goalHash = picks.goalHash(goal)
        val summary = feedback.summary(personaId)
        val languages = personas.observeLanguages(personaId, LanguageView.Picks).first()

        val gathered =
            waitingForRank.get(personaId, Triple(goalHash, persona.regions, languages))
                ?: when (
                    val result = gather(
                        personaId,
                        goal,
                        goalHash,
                        persona.regions,
                        languages,
                        summary,
                        progress
                    )
                ) {
                    is AppResult.Failure -> return result
                    is AppResult.Success -> result.value
                }
        if (gathered.candidates.isEmpty()) return AppResult.Failure(AppError.NoResults)

        progress.step(BuildStep.ChoosingByTitle)
        val ranked =
            when (val result = picks.rank(goal, summary, gathered.candidates, BATCH_SIZE, topUpBelow = TOP_UP_BELOW)) {
                is AppResult.Failure -> {
                    waitingForRank.put(personaId, Triple(goalHash, persona.regions, languages), gathered)
                    return result
                }

                is AppResult.Success -> result.value
            }
        waitingForRank.clear(personaId)

        // A first New voice pass on the title order, so page 1's small creators are among those judged.
        val titleOrder = applyNewVoice(ranked).map { it.pick }
        val judged =
            judgeRanked(
                personaId,
                JudgeContext.ForYou(goal),
                titleOrder.take(JUDGED),
                CAPTIONS,
                languages,
                progress,
                topUpTo = PICKS_PER_PAGE
            )
        val placed = applyNewVoice(judged + titleOrder.drop(JUDGED), canMoveUp = ::wasJudged)
        val batch =
            PickBatch(
                id = 0,
                personaId = personaId,
                createdAt = clock.now(),
                regions = persona.regions,
                goalHash = goalHash,
                phrases = gathered.phrases,
                picks = placed.mapIndexed { i, p -> p.toPick(rank = i, page = p.page) },
                languages = languages
            )
        picks.save(batch, keep = BATCHES_KEPT, searches = gathered.personaRegionSearches)
        return AppResult.Success(Unit)
    }

    /** Steps 1-3: phrases, searches, own uploads, details and the filter. */
    @Suppress("ReturnCount")
    private suspend fun gather(
        personaId: Long,
        goal: String,
        goalHash: String,
        regions: List<Region>,
        languages: ContentLanguages,
        summary: FeedbackSummary,
        progress: BuildProgressReporter
    ): AppResult<Gathered> {
        checkQuota(MIN_UNITS)?.let { return AppResult.Failure(it) }

        // The 4 searches shared out across the chosen languages, each phrase written in its language.
        val groups = PlanLanguageSearches.shareOut(languages, PHRASES)
        val phrases =
            when (val result = picks.writePhrases(goal, summary, picks.latestPhrases(personaId), groups, languages)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.value
            }
        val plan = PlanLanguageSearches.plan(phrases, languages, picks.searchOrder(personaId, regions))
        progress.step(BuildStep.SearchingYouTube, total = plan.searches.size)
        val found =
            when (val result = candidates.search(plan.searches) { progress.count(it, plan.searches.size) }) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.value
            }
        progress.step(BuildStep.CheckingChannels)
        val hidden = observeHidden(personaId).first()
        val own = ownChannelCandidates(personaId, goal)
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
        val kept =
            filter(
                own + details,
                hidden,
                FilterCandidatesUseCase.Rules(
                    hideRule = HideRule.HideAll,
                    regions = regions,
                    extraCountries = PlanLanguageSearches.extraCountries(languages),
                    languages = languages,
                    keep = CANDIDATES_RANKED,
                    smallCreatorFloor = SMALL_CREATOR_FLOOR,
                    toTheBack = picks.recentPickIds(personaId, BATCHES_KEPT),
                    now = clock.now()
                )
            )
        return AppResult.Success(
            Gathered(
                goalHash,
                regions,
                phrases.map {
                    it.first
                },
                kept,
                plan.personaRegionSearches
            )
        )
    }

    companion object {
        /** Search phrases per Refresh (one `search.list` each). */
        const val PHRASES = 4

        /** Picks per batch (3 pages of 12). */
        const val BATCH_SIZE = 36

        /** Fewer picks than this: OpenAI is asked once more about the rest (2 pages' worth). */
        const val TOP_UP_BELOW = 24

        /** Candidates sent to OpenAI for ranking. */
        const val CANDIDATES_RANKED = 60

        /** Small creators among those, when there are that many. */
        const val SMALL_CREATOR_FLOOR = 15

        /** Picks judged by their content per Refresh (page 1 plus 4 spares that lead page 2). */
        const val JUDGED = 16

        /** Of those, the first this many get captions (the rest: descriptions), within the caption budget. */
        const val CAPTIONS = 12

        /** Batches kept per persona (their videos go to the back of the next one). */
        const val BATCHES_KEPT = 3

        /** A Refresh doesn't start with less than this left today (it spends about 408). */
        const val MIN_UNITS = 420L
    }

    override val nestingOrder = PersonaWork.PICKS

    override suspend fun <T> whileIdle(personaId: Long, block: suspend () -> T): T =
        locks.getOrPut(personaId) { Mutex() }.withLock { block() }

    override fun forget(personaId: Long) {
        states.update { it - personaId }
        waitingForRank.clear(personaId)
        locks.remove(personaId)
    }
}
