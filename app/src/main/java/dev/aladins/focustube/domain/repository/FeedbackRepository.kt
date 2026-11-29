package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.Thumb
import kotlinx.coroutines.flow.Flow

/** A persona's thumbs up and down (one per video; a new thumb replaces the old one). */
interface FeedbackRepository {
    /** The persona's thumbs by video id. */
    fun observe(personaId: Long): Flow<Map<String, Thumb>>

    /** Ids of the videos the persona gave a thumbs down: they never show in For you again. */
    fun observeThumbsDown(personaId: Long): Flow<Set<String>>

    suspend fun get(personaId: Long, videoId: String): Thumb?

    /** Sets the persona's thumb on a video of [channelId]; null removes it. */
    suspend fun set(personaId: Long, videoId: String, channelId: String, thumb: Thumb?)

    /** The newest [limit] liked and [limit] disliked videos whose details are still saved. */
    suspend fun summary(personaId: Long, limit: Int = SUMMARY_SIZE): FeedbackSummary

    companion object {
        /** Thumbs of each kind that feed the next Refresh. */
        const val SUMMARY_SIZE = 20
    }
}
