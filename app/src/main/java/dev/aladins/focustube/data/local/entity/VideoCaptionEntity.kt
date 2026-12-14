package dev.aladins.focustube.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Row in `video_caption` (v9): a video's trimmed captions, read once and reused by picks, roadmaps,
 * AI search and Summarize. Never the whole transcript. Shared by all personas; dropped after 30 days.
 */
@Entity(tableName = "video_caption", indices = [Index("fetched_at")])
data class VideoCaptionEntity(
    @PrimaryKey @ColumnInfo(name = "video_id") val videoId: String,
    /** MANUAL, AUTO, DESCRIPTION or NONE (the video has no caption track). */
    val source: String,
    /** The caption track's language code (the spoken one for an auto track); null when unknown. */
    val language: String?,
    /** The trimmed text ("" for NONE). */
    val text: String,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long
)
