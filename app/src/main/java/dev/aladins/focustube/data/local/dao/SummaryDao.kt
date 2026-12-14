package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.aladins.focustube.data.local.entity.VideoSummaryEntity

/** Saved Summarize results (`video_summary`). */
@Dao
interface SummaryDao {
    @Query("SELECT * FROM video_summary WHERE video_id = :videoId")
    suspend fun get(videoId: String): VideoSummaryEntity?

    @Upsert
    suspend fun upsert(row: VideoSummaryEntity)

    /** The 30-day rule: summaries written before [cutoff] are dropped. */
    @Query("DELETE FROM video_summary WHERE created_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int
}
