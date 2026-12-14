package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.aladins.focustube.data.local.entity.VideoCaptionEntity

/** Saved trimmed captions (`video_caption`). */
@Dao
interface CaptionDao {
    @Query("SELECT * FROM video_caption WHERE video_id = :videoId")
    suspend fun get(videoId: String): VideoCaptionEntity?

    @Upsert
    suspend fun upsert(row: VideoCaptionEntity)

    /** The 30-day rule: captions read before [cutoff] are dropped (read again when needed). */
    @Query("DELETE FROM video_caption WHERE fetched_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int
}
