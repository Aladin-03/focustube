package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.format.normalizeText
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.AssignedVideo
import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.BuildStep
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.HideRule
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.PlannedStage
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.CandidateRepository
import dev.aladins.focustube.domain.repository.FeedbackRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.RoadmapRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A persona's roadmap build: where it is ([progress], null when idle), which roadmap it is for
 * ([roadmapId] null: a new one), the last run's error, and the roadmap the last success saved.
 */
data class RoadmapBuildState(
    val progress: BuildProgress? = null,
    val roadmapId: Long? = null,
    val error: AppError? = null,
    val builtId: Long? = null
) {
    val isRunning: Boolean get() = progress != null
}

/**
 * Builds (or rebuilds) a roadmap (ARCHITECTURE "Picks: Roadmap"): OpenAI plans 2 to 5 stages with
 * one search phrase each, one search per stage (regions in turn), the persona's own best uploads as
 * a shared pool, [FilterCandidatesUseCase] per stage with [HideRule.KeepProgress] (keep 16, at least 4
 * small creators), OpenAI assigns up to 6 videos per stage, then (v1.1) each stage's videos are
 * judged against that stage and its level ([JudgeContentUseCase]; captions for the top
 * [CAPTIONS_PER_STAGE] of each stage) and the best 3 to 5 are kept, then one save. v1.1: the
 * stages' searches take the chosen content languages in turn ([PlanLanguageSearches]), and a video
 * in a language not chosen is dropped. About 305 to 510
 * units and 2 + one judge call per stage.
 *
 * A new build of a topic the persona already has opens that roadmap instead (0 units). Nothing is
 * saved unless every step works. When assigning fails, what was gathered is kept per persona, topic
 * and regions, so Try again costs 0 units. One build at a time per persona, in the app scope.
 */
@Singleton
class BuildRoadmapUseCase @Inject constructor(
    private val personas: PersonaRepository,
    private val settings: SettingsRepository,
    private val checkQuota: CheckBuildQuotaUseCase,
    private val ownChannelCandidates: OwnChannelCandidatesUseCase,
    private val candidates: CandidateRepository,
    private val roadmaps: RoadmapRepository,
    private val feedback: FeedbackRepository,
    private val observeHidden: ObserveHiddenForPersonaUseCase,
    private val filter: FilterCandidatesUseCase,
    private val judge: JudgeContentUseCase,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope
) : PersonaWork {
    private val states = MutableStateFlow<Map<Long, RoadmapBuildState>>(emptyMap())
    private val locks = ConcurrentHashMap<Long, Mutex>()

    /** What a build gathered: the plan, all candidates in prompt order and the stage that found each. */
    private data class Gathered(
        val stages: List<PlannedStage>,
        val candidates: List<Candidate>,
        val foundFor: Map<String, Int>,
        val searches: Int
    )

    private val waitingForAssign = CandidateCache<Triple<String, List<Region>, ContentLanguages>, Gathered>()

    fun observe(personaId: Long): Flow<RoadmapBuildState> = states.map { it[personaId] ?: RoadmapBuildState() }

    /** Runs [invoke] in the app scope. */
    fun launch(
        personaId: Long,
        topic: String,
        regions: List<Region>,
        roadmapId: Long? = null,
        languages: ContentLanguages = ContentLanguages.ENGLISH
    ) {
        appScope.launch { invoke(personaId, topic, regions, roadmapId, languages) }
    }

    /** The screen opened the roadmap the last build saved. */
    fun builtShown(personaId: Long) = states.update {
        it +
            (personaId to (it[personaId] ?: RoadmapBuildState()).copy(builtId = null))
    }

    /**
     * Builds a roadmap on [topic] with [regions] and content [languages], or rebuilds roadmap
     * [roadmapId] (Refresh, or new regions or languages). Returns the roadmap's id.
     */
    suspend operator fun invoke(
        personaId: Long,
        topic: String,
        regions: List<Region>,
        roadmapId: Long? = null,
        languages: ContentLanguages = ContentLanguages.ENGLISH
    ): AppResult<Long> {
        if (roadmapId == null) roadmaps.findByTopic(personaId, topic)?.let { return AppResult.Success(it) }
        return locks.getOrPut(personaId) { Mutex() }.withLock {
            val progress =
                BuildProgressReporter(BuildProgress(BuildProgress.ROADMAP, BuildStep.PlanningStages), clock) {
                    set(personaId, RoadmapBuildState(progress = it, roadmapId = roadmapId))
                }
            val result = build(personaId, topic, regions, roadmapId, languages, progress)
            set(
                personaId,
                RoadmapBuildState(
                    roadmapId = roadmapId,
                    error = (result as? AppResult.Failure)?.error,
                    builtId = (result as? AppResult.Success)?.value
                )
            )
            result
        }
    }

    @Suppress("ReturnCount")
    private suspend fun build(
        personaId: Long,
        topic: String,
        regions: List<Region>,
        roadmapId: Long?,
        languages: ContentLanguages,
        progress: BuildProgressReporter
    ): AppResult<Long> {
        val persona = personas.observe(personaId).first() ?: return AppResult.Failure(AppError.NotFound)
        val goal = persona.goal?.takeIf { it.isNotBlank() } ?: return AppResult.Failure(AppError.Unknown)
        if (!settings.observeHasKey(ApiKey.OpenAi).first()) return AppResult.Failure(AppError.NoOpenAiKey)
        val key = Triple(normalizeText(topic), regions, languages)
        val gathered =
            waitingForAssign.get(personaId, key)
                ?: when (val result = gather(personaId, topic, goal, regions, roadmapId, languages, progress)) {
                    is AppResult.Failure -> return result
                    is AppResult.Success -> result.value
                }
        if (gathered.candidates.isEmpty()) return AppResult.Failure(AppError.NoResults)

        progress.step(BuildStep.ChoosingByTitle)
        val assigned =
            when (val result = roadmaps.assign(topic, gathered.stages, gathered.candidates, gathered.foundFor)) {
                is AppResult.Failure -> {
                    waitingForAssign.put(personaId, key, gathered)
                    return result
                }

                is AppResult.Success -> result.value
            }
        waitingForAssign.clear(personaId)
        val judged = judgeStages(personaId, topic, gathered.stages, assigned, languages, progress)
        val id = roadmaps.save(
            personaId,
            roadmapId,
            topic,
            regions,
            gathered.stages,
            judged,
            gathered.searches,
            languages
        )
        return AppResult.Success(id)
    }

    /**
     * Judges each stage's videos against that stage (one judge call per stage, in parallel), after
     * reading captions for the top [CAPTIONS_PER_STAGE] of each. Each stage keeps its best
     * [MAX_KEPT] that pass; a stage with fewer than [MIN_KEPT] is filled up to that only with videos
     * that couldn't be judged (title order). A video judged under 40 never shows. At most 2 Shorts
     * and 2 videos per channel a stage ([keepForStage]). Never fails.
     */
    private suspend fun judgeStages(
        personaId: Long,
        topic: String,
        stages: List<PlannedStage>,
        assigned: List<List<AssignedVideo>>,
        languages: ContentLanguages,
        progress: BuildProgressReporter
    ): List<List<AssignedVideo>> {
        val ranked = assigned.map { stage -> stage.map { RankedPick(it.candidate, it.reason, level = null) } }
        // The top few of every stage first, so the downloads go to them.
        val first = ranked.flatMap { it.take(CAPTIONS_PER_STAGE) }
        val videos = (first + ranked.flatten()).map { it.candidate.video }
        progress.step(BuildStep.ReadingCaptions, total = first.size)
        val reading = judge.read(videos, first.size) { done, total, paused -> progress.reading(done, total, paused) }
        progress.step(BuildStep.JudgingContent, total = stages.size)
        val summary = feedback.summary(personaId)
        val done = AtomicInteger()
        val verdicts =
            coroutineScope {
                stages.mapIndexed { i, stage ->
                    async {
                        judge.judge(
                            personaId,
                            JudgeContext.Stage(topic, stage),
                            summary,
                            ranked[i].map {
                                it.candidate
                            },
                            reading
                        )
                            .also { progress.count(done.incrementAndGet(), stages.size) }
                    }
                }.awaitAll()
            }
        return ranked.mapIndexed { i, stage ->
            val merged = JudgeContentUseCase.merge(stage, verdicts[i], reading, languages)
            keepForStage(merged).map { AssignedVideo(it.candidate, it.reason, it.contentChecked, it.lang) }
        }
    }

    /** Steps 1-3: quota check, plan, one search per stage, own uploads, details and the filter per stage. */
    @Suppress("ReturnCount")
    private suspend fun gather(
        personaId: Long,
        topic: String,
        goal: String,
        regions: List<Region>,
        roadmapId: Long?,
        languages: ContentLanguages,
        progress: BuildProgressReporter
    ): AppResult<Gathered> {
        checkQuota(MIN_UNITS)?.let { return AppResult.Failure(it) }
        val stages =
            when (val result = roadmaps.plan(topic, goal, feedback.summary(personaId), languages)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.value
            }
        progress.step(BuildStep.SearchingYouTube, total = stages.size)

        // One search per stage, so each stage has its own pool; a video found twice stays with the
        // earlier stage. The stages take the chosen languages in turn (the plan wrote each phrase so).
        val groups = PlanLanguageSearches.shareOut(languages, stages.size)
        val plan =
            PlanLanguageSearches.plan(
                stages.mapIndexed { i, stage -> stage.searchPhrase to groups[i] },
                languages,
                roadmaps.searchOrder(roadmapId, regions)
            )
        val pools = mutableListOf<List<String>>()
        val seen = mutableSetOf<String>()
        stages.indices.forEach { i ->
            // A roadmap always has a region, so every stage has its search.
            val search = plan.searches.getOrNull(i)
            when (
                val result = if (search ==
                    null
                ) {
                    AppResult.Success(emptyList())
                } else {
                    candidates.search(listOf(search))
                }
            ) {
                is AppResult.Failure -> return result
                is AppResult.Success -> pools += result.value.filter { seen.add(it) }
            }
            progress.count(i + 1, stages.size)
        }
        progress.step(BuildStep.CheckingChannels)
        val hidden = observeHidden(personaId).first()
        val own = ownChannelCandidates(personaId, goal)
        val wanted = filter.byId(pools.flatten(), hidden, HideRule.KeepProgress, own.map { it.video.id }.toSet())
        val details =
            when (val result = candidates.details(wanted)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.value.associateBy { it.video.id }
            }
        val now = clock.now()
        val stagePools = pools.map { ids ->
            filter(
                ids.mapNotNull {
                    details[it]
                },
                hidden,
                rules(regions, languages, STAGE_POOL, STAGE_SMALL_FLOOR, now)
            )
        }
        val ownPool = filter(own, hidden, rules(regions, languages, OwnChannelCandidatesUseCase.MAX, 0, now))
        val foundFor = stagePools.flatMapIndexed { i, pool -> pool.map { it.video.id to i } }.toMap()
        val searches = plan.personaRegionSearches
        return AppResult.Success(Gathered(stages, stagePools.flatten() + ownPool, foundFor, searches))
    }

    private fun rules(
        regions: List<Region>,
        languages: ContentLanguages,
        keep: Int,
        floor: Int,
        now: kotlin.time.Instant
    ) = FilterCandidatesUseCase.Rules(
        hideRule = HideRule.KeepProgress,
        regions = regions,
        extraCountries = PlanLanguageSearches.extraCountries(languages),
        languages = languages,
        keep = keep,
        smallCreatorFloor = floor,
        now = now
    )

    private fun set(personaId: Long, state: RoadmapBuildState) = states.update { it + (personaId to state) }

    companion object {
        /** Candidates kept per stage, and the small creators among them when there are that many. */
        const val STAGE_POOL = 16
        const val STAGE_SMALL_FLOOR = 4

        /** Videos per stage that get captions (the others are judged from descriptions). */
        const val CAPTIONS_PER_STAGE = 4

        /** Videos a stage keeps after judging: at most [MAX_KEPT]; filled to [MIN_KEPT] only with unjudged ones. */
        const val MAX_KEPT = 5
        const val MIN_KEPT = 3

        /** At most this many Shorts, and this many videos from one channel, in a stage. */
        const val MAX_SHORTS_PER_STAGE = 2
        const val MAX_PER_CHANNEL_PER_STAGE = 2

        /**
         * A stage's videos from its [merged] list (best first): the passing ones up to [MAX_KEPT],
         * then videos that couldn't be judged only up to [MIN_KEPT]; at most
         * [MAX_SHORTS_PER_STAGE] Shorts and [MAX_PER_CHANNEL_PER_STAGE] from one channel, a
         * skipped video's place going to the next best.
         */
        fun keepForStage(merged: List<RankedPick>): List<RankedPick> {
            val kept = mutableListOf<RankedPick>()
            fun fits(pick: RankedPick): Boolean {
                val video = pick.candidate.video
                return (!video.isShort || kept.count { it.candidate.video.isShort } < MAX_SHORTS_PER_STAGE) &&
                    kept.count { it.candidate.video.channelId == video.channelId } < MAX_PER_CHANNEL_PER_STAGE
            }
            for (pick in merged.filter { it.contentChecked == true }) {
                if (kept.size >= MAX_KEPT) break
                if (fits(pick)) kept += pick
            }
            for (pick in merged.filter { it.contentChecked == false }) {
                if (kept.size >= MIN_KEPT) break
                if (fits(pick)) kept += pick
            }
            return kept
        }

        /** A build doesn't start with less than this left today (it spends 305 to 510). */
        const val MIN_UNITS = 520L
    }

    override val nestingOrder = PersonaWork.ROADMAP

    override suspend fun <T> whileIdle(personaId: Long, block: suspend () -> T): T =
        locks.getOrPut(personaId) { Mutex() }.withLock { block() }

    override fun forget(personaId: Long) {
        states.update { it - personaId }
        waitingForAssign.clear(personaId)
        locks.remove(personaId)
    }
}
