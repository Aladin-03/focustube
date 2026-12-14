package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.aladins.focustube.data.local.entity.ContentScoreEntity

/** Content scores (`content_score`), per persona, video and context. */
@Dao
interface ContentScoreDao {
    @Query("SELECT * FROM content_score WHERE persona_id = :personaId AND context_hash = :contextHash")
    suspend fun forContext(personaId: Long, contextHash: String): List<ContentScoreEntity>

    @Upsert
    suspend fun upsert(rows: List<ContentScoreEntity>)

    /** Scores judged before [cutoff] are dropped on app start. */
    @Query("DELETE FROM content_score WHERE scored_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int

    /** Persona delete: removes all of the persona's `content_score` rows. */
    @Query("DELETE FROM content_score WHERE persona_id = :personaId")
    suspend fun deleteForPersona(personaId: Long)
}
