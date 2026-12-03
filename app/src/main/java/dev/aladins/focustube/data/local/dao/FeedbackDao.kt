package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.aladins.focustube.data.local.entity.FeedbackEntity
import dev.aladins.focustube.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.Flow

/** Thumbs up and down. */
@Dao
interface FeedbackDao {
    @Query("SELECT * FROM feedback WHERE persona_id = :personaId")
    fun observe(personaId: Long): Flow<List<FeedbackEntity>>

    @Query("SELECT * FROM feedback WHERE persona_id = :personaId AND video_id = :videoId")
    suspend fun get(personaId: Long, videoId: String): FeedbackEntity?

    @Upsert
    suspend fun upsert(feedback: FeedbackEntity)

    @Query("DELETE FROM feedback WHERE persona_id = :personaId AND video_id = :videoId")
    suspend fun delete(personaId: Long, videoId: String)

    /** The persona's newest [limit] thumbs of [type] whose videos are still saved, newest first. */
    @Query(
        "SELECT video.* FROM feedback f JOIN video ON video.youtube_id = f.video_id " +
            "WHERE f.persona_id = :personaId AND f.type = :type ORDER BY f.at DESC LIMIT :limit"
    )
    suspend fun recentVideos(personaId: Long, type: String, limit: Int): List<VideoEntity>

    /** Persona delete: removes all of the persona's `feedback` rows. */
    @Query("DELETE FROM feedback WHERE persona_id = :personaId")
    suspend fun deleteForPersona(personaId: Long)
}
