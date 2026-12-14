package dev.aladins.focustube.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Row in `video_summary` (v9): a Summarize result, shared by all personas. Its video is kept while
 * the summary is; both are dropped after 30 days.
 */
@Entity(tableName = "video_summary", indices = [Index("created_at")])
data class VideoSummaryEntity(
    @PrimaryKey @ColumnInfo(name = "video_id") val videoId: String,
    @ColumnInfo(name = "prompt_version") val promptVersion: Int,
    /** CAPTIONS or DESCRIPTION: what it was written from. */
    val source: String,
    /** JSON array of 4 to 6 points. */
    val points: String,
    /** BEGINNER, INTERMEDIATE or ADVANCED; null if OpenAI gave none. */
    val level: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long
)
