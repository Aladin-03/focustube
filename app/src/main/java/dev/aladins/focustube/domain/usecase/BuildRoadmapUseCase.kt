package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.format.normalizeText
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.HideRule
import dev.aladins.focustube.domain.model.PlannedStage
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.CandidateRepository
import dev.aladins.focustube.domain.repository.FeedbackRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.RoadmapRepository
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

/** What the roadmap status line says while a build runs. */
enum class RoadmapBuildStep { Planning, Finding }

/**
 * A persona's roadmap build: the step running now (null when idle), which roadmap it is for
 * ([roadmapId] null: a new one), the last run's error, and the roadmap the last success saved.
 */
data class RoadmapBuildState(
    val step: RoadmapBuildStep? = null,
    val roadmapId: Long? = null,
    val error: AppError? = null,
    val builtId: Long? = null
)

/**
 * Builds (or rebuilds) a roadmap (ARCHITECTURE "Picks: Roadmap"): OpenAI plans 2 to 5 stages with
 * one search phrase each, one search per stage (regions in turn), the persona's own best uploads as
 * a shared pool, [FilterCandidatesUseCase] per stage with [HideRule.KeepProgress] (keep 16, at least 4
 * small creators), OpenAI assigns 3 to 5 videos per stage, then one save. About 305 to 510 units
 * and 2 OpenAI calls.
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

    private val waitingForAssign = CandidateCache<Pair<String, List<Region>>, Gathered>()

    fun observe(personaId: Long): Flow<RoadmapBuildState> = states.map { it[personaId] ?: RoadmapBuildState() }

    /** Runs [invoke] in the app scope. */
    fun launch(personaId: Long, topic: String, regions: List<Region>, roadmapId: Long? = null) {
        appScope.launch { invoke(personaId, topic, regions, roadmapId) }
    }

    /** The screen opened the roadmap the last build saved. */
    fun builtShown(personaId: Long) = states.update {
        it +
            (personaId to (it[personaId] ?: RoadmapBuildState()).copy(builtId = null))
    }

    /**
     * Builds a roadmap on [topic] with [regions], or rebuilds roadmap [roadmapId] (Refresh, or new
     * regions). Returns the roadmap's id.
     */
    suspend operator fun invoke(
        personaId: Long,
        topic: String,
        regions: List<Region>,
        roadmapId: Long? = null
    ): AppResult<Long> {
        if (roadmapId == null) roadmaps.findByTopic(personaId, topic)?.let { return AppResult.Success(it) }
        return locks.getOrPut(personaId) { Mutex() }.withLock {
            set(personaId, RoadmapBuildState(step = RoadmapBuildStep.Planning, roadmapId = roadmapId))
            val result = build(personaId, topic, regions, roadmapId)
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
        roadmapId: Long?
    ): AppResult<Long> {
        val persona = personas.observe(personaId).first() ?: return AppResult.Failure(AppError.NotFound)
        val goal = persona.goal?.takeIf { it.isNotBlank() } ?: return AppResult.Failure(AppError.Unknown)
        if (!settings.observeHasKey(ApiKey.OpenAi).first()) return AppResult.Failure(AppError.NoOpenAiKey)
        val key = normalizeText(topic) to regions
        val gathered =
            waitingForAssign.get(personaId, key)
                ?: when (val result = gather(personaId, topic, goal, regions, roadmapId)) {
                    is AppResult.Failure -> return result
                    is AppResult.Success -> result.value
                }
        if (gathered.candidates.isEmpty()) return AppResult.Failure(AppError.NoResults)

        val assigned =
            when (val result = roadmaps.assign(topic, gathered.stages, gathered.candidates, gathered.foundFor)) {
                is AppResult.Failure -> {
                    waitingForAssign.put(personaId, key, gathered)
                    return result
                }

                is AppResult.Success -> result.value
            }
        waitingForAssign.clear(personaId)
        val id = roadmaps.save(personaId, roadmapId, topic, regions, gathered.stages, assigned, gathered.searches)
        return AppResult.Success(id)
    }

    /** Steps 1-3: quota check, plan, one search per stage, own uploads, details and the filter per stage. */
    @Suppress("ReturnCount")
    private suspend fun gather(
        personaId: Long,
        topic: String,
        goal: String,
        regions: List<Region>,
        roadmapId: Long?
    ): AppResult<Gathered> {
        checkQuota(MIN_UNITS)?.let { return AppResult.Failure(it) }
        val stages =
            when (val result = roadmaps.plan(topic, goal, feedback.summary(personaId))) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.value
            }
        set(personaId, RoadmapBuildState(step = RoadmapBuildStep.Finding, roadmapId = roadmapId))

        // One search per stage, so each stage has its own pool; a video found twice stays with the earlier stage.
        val order = roadmaps.searchOrder(roadmapId, regions)
        val pools = mutableListOf<List<String>>()
        val seen = mutableSetOf<String>()
        stages.forEachIndexed { i, stage ->
            val region = if (order.isEmpty()) emptyList() else listOf(order[i % order.size])
            when (val result = candidates.search(listOf(stage.searchPhrase), region)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> pools += result.value.filter { seen.add(it) }
            }
        }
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
            filter(ids.mapNotNull { details[it] }, hidden, rules(regions, STAGE_POOL, STAGE_SMALL_FLOOR, now))
        }
        val ownPool = filter(own, hidden, rules(regions, OwnChannelCandidatesUseCase.MAX, 0, now))
        val foundFor = stagePools.flatMapIndexed { i, pool -> pool.map { it.video.id to i } }.toMap()
        return AppResult.Success(Gathered(stages, stagePools.flatten() + ownPool, foundFor, searches = stages.size))
    }

    private fun rules(regions: List<Region>, keep: Int, floor: Int, now: kotlin.time.Instant) =
        FilterCandidatesUseCase.Rules(
            hideRule = HideRule.KeepProgress,
            regions = regions,
            keep = keep,
            smallCreatorFloor = floor,
            now = now
        )

    private fun set(personaId: Long, state: RoadmapBuildState) = states.update { it + (personaId to state) }

    companion object {
        /** Candidates kept per stage, and the small creators among them when there are that many. */
        const val STAGE_POOL = 16
        const val STAGE_SMALL_FLOOR = 4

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
