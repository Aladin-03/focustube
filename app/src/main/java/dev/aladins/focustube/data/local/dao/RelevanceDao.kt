package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.aladins.focustube.data.local.entity.VideoEntity
import dev.aladins.focustube.data.local.entity.VideoRelevanceEntity
import kotlinx.coroutines.flow.Flow

/** Relevance scores of videos for a persona's goal. */
@Dao
interface RelevanceDao {
    @Query("SELECT * FROM video_relevance WHERE persona_id = :personaId")
    fun observe(personaId: Long): Flow<List<VideoRelevanceEntity>>

    /**
     * Uploads of the persona's channels that have no score for [goalHash] (never scored, or scored
     * for an older goal), newest first. Live and upcoming videos (duration 0) are included: they
     * are scored like the rest.
     */
    @Query(
        "SELECT video.* FROM persona_channel pc JOIN channel_upload cu ON cu.channel_id = pc.channel_id " +
            "JOIN video ON video.youtube_id = cu.video_id " +
            "LEFT JOIN video_relevance r ON r.persona_id = pc.persona_id AND r.video_id = cu.video_id " +
            "WHERE pc.persona_id = :personaId AND (r.video_id IS NULL OR r.goal_hash != :goalHash) " +
            "ORDER BY cu.published_at DESC LIMIT :limit"
    )
    suspend fun unscored(personaId: Long, goalHash: String, limit: Int): List<VideoEntity>

    /** How many of the persona's uploads still need a score for [goalHash]. */
    @Query(
        "SELECT COUNT(*) FROM persona_channel pc JOIN channel_upload cu ON cu.channel_id = pc.channel_id " +
            "JOIN video ON video.youtube_id = cu.video_id " +
            "LEFT JOIN video_relevance r ON r.persona_id = pc.persona_id AND r.video_id = cu.video_id " +
            "WHERE pc.persona_id = :personaId AND (r.video_id IS NULL OR r.goal_hash != :goalHash)"
    )
    suspend fun countUnscored(personaId: Long, goalHash: String): Int

    @Upsert
    suspend fun upsert(rows: List<VideoRelevanceEntity>)

    /** Scores of videos whose details are gone (their channel was dropped). */
    @Query("DELETE FROM video_relevance WHERE video_id NOT IN (SELECT youtube_id FROM video)")
    suspend fun deleteOrphans(): Int

    /** Persona delete: removes all of the persona's `video_relevance` rows. */
    @Query("DELETE FROM video_relevance WHERE persona_id = :personaId")
    suspend fun deleteForPersona(personaId: Long)
}
