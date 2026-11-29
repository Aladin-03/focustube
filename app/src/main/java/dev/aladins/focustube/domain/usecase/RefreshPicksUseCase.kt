package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.HideRule
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.PickBatch
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.CandidateRepository
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.FeedbackRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.PicksRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A persona's For you Refresh: running or not, and the last run's error (null after a success). */
data class PicksRefreshState(val isRunning: Boolean = false, val error: AppError? = null)

/**
 * One For you Refresh (ARCHITECTURE "Picks: For you"): new search phrases (OpenAI), 4 searches with
 * the persona's regions rotated, the persona's best-scored own uploads, [FilterCandidatesUseCase],
 * ranking (OpenAI), [ApplyNewVoiceQuotaUseCase], then one save. About 408 units and 2 OpenAI calls.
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
    private val quota: QuotaRepository,
    private val channels: ChannelRepository,
    private val candidates: CandidateRepository,
    private val picks: PicksRepository,
    private val feedback: FeedbackRepository,
    private val observeHidden: ObserveHiddenForPersonaUseCase,
    private val filter: FilterCandidatesUseCase,
    private val applyNewVoice: ApplyNewVoiceQuotaUseCase,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope
) {
    private val states = MutableStateFlow<Map<Long, PicksRefreshState>>(emptyMap())
    private val locks = ConcurrentHashMap<Long, Mutex>()

    /** Candidates gathered by a run whose ranking failed. */
    private data class Gathered(
        val goalHash: String,
        val regions: List<Region>,
        val phrases: List<String>,
        val candidates: List<Candidate>
    )

    private val waitingForRank = ConcurrentHashMap<Long, Gathered>()

    fun observe(personaId: Long): Flow<PicksRefreshState> = states.map { it[personaId] ?: PicksRefreshState() }

    /** Runs a Refresh in the app scope. */
    fun launch(personaId: Long) {
        appScope.launch { invoke(personaId) }
    }

    /** Forgets the last run's error (the screen showed it and the user moved on). */
    fun clearError(personaId: Long) = states.update {
        it +
            (personaId to (it[personaId] ?: PicksRefreshState()).copy(error = null))
    }

    suspend operator fun invoke(personaId: Long): AppResult<Unit> = locks.getOrPut(personaId) { Mutex() }.withLock {
        states.update { it + (personaId to PicksRefreshState(isRunning = true)) }
        val result = refresh(personaId)
        states.update { it + (personaId to PicksRefreshState(error = (result as? AppResult.Failure)?.error)) }
        result
    }

    @Suppress("ReturnCount")
    private suspend fun refresh(personaId: Long): AppResult<Unit> {
        val persona = personas.observe(personaId).first() ?: return AppResult.Failure(AppError.NotFound)
        val goal = persona.goal?.takeIf { it.isNotBlank() } ?: return AppResult.Failure(AppError.Unknown)
        if (!settings.observeHasOpenAiKey().first()) return AppResult.Failure(AppError.NoOpenAiKey)
        val goalHash = picks.goalHash(goal)
        val summary = feedback.summary(personaId)

        val gathered =
            waitingForRank[personaId]?.takeIf { it.goalHash == goalHash && it.regions == persona.regions }
                ?: when (val result = gather(personaId, goal, goalHash, persona.regions, summary)) {
                    is AppResult.Failure -> return result
                    is AppResult.Success -> result.value
                }
        if (gathered.candidates.isEmpty()) return AppResult.Failure(AppError.NoResults)

        val ranked =
            when (val result = picks.rank(goal, summary, gathered.candidates, BATCH_SIZE)) {
                is AppResult.Failure -> {
                    waitingForRank[personaId] = gathered
                    return result
                }

                is AppResult.Success -> result.value
            }
        waitingForRank.remove(personaId)

        val placed = applyNewVoice(ranked)
        val batch =
            PickBatch(
                id = 0,
                personaId = personaId,
                createdAt = clock.now(),
                regions = persona.regions,
                goalHash = goalHash,
                phrases = gathered.phrases,
                picks =
                    placed.mapIndexed { i, p ->
                        Pick(p.pick.candidate.video, rank = i, page = p.page, p.pick.reason, p.pick.level, p.isNewVoice)
                    }
            )
        picks.save(batch, keep = BATCHES_KEPT)
        return AppResult.Success(Unit)
    }

    /** Steps 1-3: phrases, searches, own uploads, details and the filter. */
    @Suppress("ReturnCount")
    private suspend fun gather(
        personaId: Long,
        goal: String,
        goalHash: String,
        regions: List<Region>,
        summary: FeedbackSummary
    ): AppResult<Gathered> {
        val today = quota.observeToday().first()
        if (today.isExhausted) return AppResult.Failure(AppError.QuotaExceeded)
        if (today.dailyLimit - today.usedToday < MIN_UNITS) return AppResult.Failure(AppError.NotEnoughQuota)

        val phrases =
            when (val result = picks.writePhrases(goal, summary, picks.latestPhrases(personaId), PHRASES)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.value
            }
        val found =
            when (val result = candidates.search(phrases, regions)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.value
            }
        val hidden = observeHidden(personaId).first()
        val own = ownChannelCandidates(personaId, goal)
        val details =
            when (
                val result = candidates.details(
                    filter.byId(
                        found,
                        hidden,
                        HideRule.ForYou,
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
                    hideRule = HideRule.ForYou,
                    regions = regions,
                    keep = CANDIDATES_RANKED,
                    smallCreatorFloor = SMALL_CREATOR_FLOOR,
                    toTheBack = picks.recentPickIds(personaId, BATCHES_KEPT),
                    now = clock.now()
                )
            )
        return AppResult.Success(Gathered(goalHash, regions, phrases, kept))
    }

    /** The persona's own uploads scored at least [OWN_MIN_SCORE] for the current goal, best [OWN_MAX] (free). */
    private suspend fun ownChannelCandidates(personaId: Long, goal: String): List<Candidate> {
        val subscribers = channels.observeFollowed(personaId).first().associate { it.id to it.subscriberCount }
        return channels.observeFeedCandidates(personaId, goal, since = Instant.DISTANT_FUTURE, minScore = OWN_MIN_SCORE)
            .first()
            .filter { it.relevance?.isCurrent == true }
            .sortedByDescending { it.relevance?.score }
            .take(OWN_MAX)
            .map { Candidate(it.video, subscribers[it.video.channelId], country = null, isOwnChannel = true) }
    }

    companion object {
        /** Search phrases per Refresh (one `search.list` each). */
        const val PHRASES = 4

        /** Picks per batch (3 pages of 12). */
        const val BATCH_SIZE = 36

        /** Candidates sent to OpenAI for ranking. */
        const val CANDIDATES_RANKED = 60

        /** Small creators among those, when there are that many. */
        const val SMALL_CREATOR_FLOOR = 15

        /** Batches kept per persona (their videos go to the back of the next one). */
        const val BATCHES_KEPT = 3

        /** Own-channel uploads added at most, and the score they need for the current goal. */
        const val OWN_MAX = 20
        const val OWN_MIN_SCORE = 60

        /** A Refresh doesn't start with less than this left today (it spends about 408). */
        const val MIN_UNITS = 420L
    }
}
