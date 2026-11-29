package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Relevance
import kotlinx.coroutines.flow.Flow

/**
 * How well the uploads of a persona's channels fit its goal, scored by OpenAI and saved per
 * persona and goal. Saved scores are never asked for again for the same goal.
 */
interface RelevanceRepository {
    /** The persona's scores by video id; [Relevance.isCurrent] is false for scores of an older goal. */
    fun observeScores(personaId: Long, goal: String): Flow<Map<String, Relevance>>

    /** How many of the persona's uploads have no score for [goal] yet. */
    suspend fun countUnscored(personaId: Long, goal: String): Int

    /**
     * Scores every upload of the persona's channels that has no score for [goal], 50 per OpenAI
     * call, saving each batch as it arrives. Runs once at a time per persona; a second call waits
     * and then finds nothing left. Returns how many videos were scored, or the error that stopped
     * it (scores saved before it are kept).
     */
    suspend fun scoreUnscored(personaId: Long, goal: String): AppResult<Int>

    /** Drops scores of videos that are no longer saved. */
    suspend fun removeStale()
}
