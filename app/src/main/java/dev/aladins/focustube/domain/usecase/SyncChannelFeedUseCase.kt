package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.RelevanceRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the feed's status line says while [SyncChannelFeedUseCase] works. */
enum class FeedSyncStep { LoadingUploads, Sorting }

/** A persona's feed sync: the step running now (null when idle) and the last run's error. */
data class FeedSyncState(val step: FeedSyncStep? = null, val error: AppError? = null)

/**
 * Brings a persona's Channels feed up to date with what is saved on the phone:
 * 1. loads the back catalog (newest uploads up to 300) of its channels that don't have it yet
 *    (YouTube, once per channel, shared by all personas);
 * 2. for a persona with a goal and an OpenAI key, scores the uploads that have no score for the
 *    current goal (OpenAI, 50 per call).
 * Both steps only do what is missing, so running it again costs nothing. It runs once at a time
 * per persona. An error stops it and keeps everything saved so far; the next run continues.
 *
 * Triggers: adding a channel, Check now / Refresh, the daily check, More uploads on a channel
 * page, a goal change, and opening the feed when something is missing ([runIfNeeded]).
 */
@Singleton
class SyncChannelFeedUseCase @Inject constructor(
    private val channels: ChannelRepository,
    private val relevance: RelevanceRepository,
    private val personas: PersonaRepository,
    private val settings: SettingsRepository,
    @ApplicationScope private val appScope: CoroutineScope
) : PersonaWork {
    private val states = MutableStateFlow<Map<Long, FeedSyncState>>(emptyMap())
    private val locks = ConcurrentHashMap<Long, Mutex>()

    /** Personas whose automatic run failed at OpenAI in this app run: opening the feed won't retry. */
    private val autoScoringPaused: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    fun observe(personaId: Long): Flow<FeedSyncState> = states.map { it[personaId] ?: FeedSyncState() }

    /** Runs [invoke] in the app scope, so leaving the screen doesn't stop it. */
    fun launch(personaId: Long) {
        appScope.launch { invoke(personaId) }
    }

    /** Runs both steps; an explicit run (Refresh, add, goal change) also retries scoring after an error. */
    suspend operator fun invoke(personaId: Long): AppResult<Unit> = run(personaId, automatic = false)

    /** On opening the feed: runs only if something is missing, and doesn't retry OpenAI after an error. */
    suspend fun runIfNeeded(personaId: Long): AppResult<Unit> = run(personaId, automatic = true)

    private suspend fun run(personaId: Long, automatic: Boolean): AppResult<Unit> =
        locks.getOrPut(personaId) { Mutex() }.withLock {
            val persona = personas.observe(personaId).first() ?: return@withLock AppResult.Success(Unit)
            set(personaId, FeedSyncState())
            // No YouTube key: skip quietly (nothing sent, nothing counted); the tab shows screen 19.
            if (!settings.observeHasKey(ApiKey.YouTube).first()) return@withLock AppResult.Success(Unit)

            val missing = channels.withoutBackCatalog(personaId)
            if (missing.isNotEmpty()) {
                set(personaId, FeedSyncState(FeedSyncStep.LoadingUploads))
                for (channelId in missing) {
                    val result = channels.loadBackCatalog(channelId)
                    if (result is AppResult.Failure) return@withLock fail(personaId, result)
                }
            }

            val goal = persona.goal?.takeIf { it.isNotBlank() }
            val canScore = goal != null && settings.observeHasKey(ApiKey.OpenAi).first()
            if (canScore && !(automatic && personaId in autoScoringPaused) &&
                relevance.countUnscored(personaId, goal!!) > 0
            ) {
                set(personaId, FeedSyncState(FeedSyncStep.Sorting))
                val result = relevance.scoreUnscored(personaId, goal)
                if (result is AppResult.Failure) {
                    if (result.error != AppError.Network) autoScoringPaused += personaId
                    return@withLock fail(personaId, result)
                }
                autoScoringPaused -= personaId
            }
            set(personaId, FeedSyncState())
            AppResult.Success(Unit)
        }

    private fun fail(personaId: Long, failure: AppResult.Failure): AppResult.Failure {
        set(personaId, FeedSyncState(error = failure.error))
        return failure
    }

    private fun set(personaId: Long, state: FeedSyncState) = states.update { it + (personaId to state) }

    override val nestingOrder = PersonaWork.FEED_SYNC

    override suspend fun <T> whileIdle(personaId: Long, block: suspend () -> T): T =
        locks.getOrPut(personaId) { Mutex() }.withLock { block() }

    override fun forget(personaId: Long) {
        states.update { it - personaId }
        autoScoringPaused -= personaId
        locks.remove(personaId)
    }
}
