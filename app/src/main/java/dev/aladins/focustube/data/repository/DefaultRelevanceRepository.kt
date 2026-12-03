package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.local.dao.RelevanceDao
import dev.aladins.focustube.data.local.entity.VideoRelevanceEntity
import dev.aladins.focustube.data.mapper.toDomain
import dev.aladins.focustube.data.mapper.toLevel
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.openai.prompts.ScoreAnswer
import dev.aladins.focustube.data.remote.openai.prompts.ScoreItem
import dev.aladins.focustube.data.remote.openai.prompts.ScoreVideosPrompt
import dev.aladins.focustube.domain.model.Relevance
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.RelevanceRepository
import dev.aladins.focustube.domain.usecase.PersonaWork
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [RelevanceRepository] on Room and OpenAI. What gets sent is decided by the database (uploads
 * with no score for this goal's hash), so a video is scored at most once per goal; a per-persona
 * lock stops two runs from sending the same videos at the same time.
 */
@Singleton
class DefaultRelevanceRepository @Inject constructor(
    private val dao: RelevanceDao,
    private val openAi: OpenAiDataSource,
    private val clock: Clock
) : RelevanceRepository,
    PersonaWork {
    private val locks = ConcurrentHashMap<Long, Mutex>()

    override fun observeScores(personaId: Long, goal: String): Flow<Map<String, Relevance>> {
        val hash = GoalHash.forScores(goal)
        return dao.observe(personaId).map { rows ->
            rows.associate { it.videoId to Relevance(it.score, it.level.toLevel(), isCurrent = it.goalHash == hash) }
        }
    }

    override suspend fun countUnscored(personaId: Long, goal: String): Int =
        dao.countUnscored(personaId, GoalHash.forScores(goal))

    override suspend fun scoreUnscored(personaId: Long, goal: String): AppResult<Int> =
        locks.getOrPut(personaId) { Mutex() }.withLock {
            val hash = GoalHash.forScores(goal)
            var scored = 0
            while (true) {
                val batch = dao.unscored(personaId, hash, BATCH_SIZE).map { it.toDomain() }
                if (batch.isEmpty()) break
                when (val result = score(goal, batch)) {
                    is AppResult.Failure -> return@withLock result

                    is AppResult.Success -> {
                        val now = clock.now().toEpochMilliseconds()
                        dao.upsert(
                            batch.map { video ->
                                val item = result.value[video.id]
                                VideoRelevanceEntity(
                                    personaId = personaId,
                                    videoId = video.id,
                                    goalHash = hash,
                                    // Left out by OpenAI twice: saved as unrelated so it isn't sent again.
                                    score = item?.score?.coerceIn(0, MAX_SCORE) ?: 0,
                                    level = item?.level?.lowercase()?.takeIf { it in LEVELS }?.uppercase(),
                                    scoredAt = now
                                )
                            }
                        )
                        scored += batch.size
                    }
                }
            }
            AppResult.Success(scored)
        }

    /**
     * One OpenAI call for [videos] (plus one more for any it left out). Returns the items by video
     * id; ids still missing are absent.
     */
    private suspend fun score(goal: String, videos: List<Video>): AppResult<Map<String, ScoreItem>> {
        val first =
            when (val answer = ask(goal, videos)) {
                is AppResult.Failure -> return answer
                is AppResult.Success -> answer.value
            }
        val missing = videos.filter { it.id !in first }
        if (missing.isEmpty()) return AppResult.Success(first)
        return when (val again = ask(goal, missing)) {
            is AppResult.Failure -> again
            is AppResult.Success -> AppResult.Success(first + again.value)
        }
    }

    private suspend fun ask(goal: String, videos: List<Video>): AppResult<Map<String, ScoreItem>> = when (
        val answer =
            openAi.chatJson(
                ScoreVideosPrompt.SYSTEM,
                ScoreVideosPrompt.user(goal, videos),
                ScoreAnswer.serializer()
            )
    ) {
        is AppResult.Failure -> answer

        is AppResult.Success ->
            AppResult.Success(
                answer.value.items
                    .filter { it.n in 1..videos.size }
                    .associateBy { videos[it.n - 1].id }
            )
    }

    override suspend fun removeStale() {
        dao.deleteOrphans()
    }

    private companion object {
        const val BATCH_SIZE = 50
        const val MAX_SCORE = 100
        val LEVELS = setOf("beginner", "intermediate", "advanced")
    }

    override val nestingOrder = PersonaWork.RELEVANCE

    override suspend fun <T> whileIdle(personaId: Long, block: suspend () -> T): T =
        locks.getOrPut(personaId) { Mutex() }.withLock { block() }

    override fun forget(personaId: Long) {
        locks.remove(personaId)
    }
}
