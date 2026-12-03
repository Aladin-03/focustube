package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.aladins.focustube.data.local.entity.HistoryEntity
import dev.aladins.focustube.data.local.entity.HistoryRow
import kotlinx.coroutines.flow.Flow

/** A persona's History. */
@Dao
interface HistoryDao {
    @Query(
        "SELECT video.*, h.last_watched_at, h.position_sec, h.duration_sec AS history_duration_sec, " +
            "h.is_watched, h.watched_at, h.completed_at FROM history h " +
            "JOIN video ON video.youtube_id = h.video_id WHERE h.persona_id = :personaId " +
            "ORDER BY h.last_watched_at DESC"
    )
    fun observe(personaId: Long): Flow<List<HistoryRow>>

    @Query("SELECT * FROM history WHERE persona_id = :personaId")
    fun observeEntries(personaId: Long): Flow<List<HistoryEntity>>

    @Query("SELECT video_id FROM history WHERE persona_id = :personaId AND is_watched = 1")
    fun observeWatchedIds(personaId: Long): Flow<List<String>>

    @Query("SELECT video_id FROM history WHERE persona_id = :personaId AND completed_at IS NOT NULL")
    fun observeCompletedIds(personaId: Long): Flow<List<String>>

    /** Videos the persona's feeds leave out: watched or completed. */
    @Query(
        "SELECT video_id FROM history WHERE persona_id = :personaId AND (is_watched = 1 OR completed_at IS NOT NULL)"
    )
    fun observeHiddenIds(personaId: Long): Flow<List<String>>

    @Query("SELECT * FROM history WHERE persona_id = :personaId AND video_id = :videoId")
    suspend fun get(personaId: Long, videoId: String): HistoryEntity?

    @Upsert
    suspend fun upsert(entry: HistoryEntity)

    @Query("UPDATE history SET completed_at = :at WHERE persona_id = :personaId AND video_id = :videoId")
    suspend fun setCompletedAt(personaId: Long, videoId: String, at: Long?)

    @Query("DELETE FROM history WHERE persona_id = :personaId AND video_id = :videoId")
    suspend fun delete(personaId: Long, videoId: String)

    /** Clear history, and the persona delete's `history` step. */
    @Query("DELETE FROM history WHERE persona_id = :personaId")
    suspend fun clear(personaId: Long)
}
