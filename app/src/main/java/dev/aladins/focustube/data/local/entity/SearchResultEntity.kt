package dev.aladins.focustube.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** Row in `search_result`: a video at a position in a saved search. */
@Entity(
    tableName = "search_result",
    primaryKeys = ["cache_id", "rank"],
    foreignKeys = [
        ForeignKey(
            entity = SearchCacheEntity::class,
            parentColumns = ["id"],
            childColumns = ["cache_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("video_id")]
)
data class SearchResultEntity(
    @ColumnInfo(name = "cache_id") val cacheId: Long,
    @ColumnInfo(name = "video_id") val videoId: String,
    val rank: Int,
    /** AI search only (Milestone 7). */
    val reason: String? = null,
    /** AI search only (Milestone 7). */
    val level: String? = null,
    /** AI search only (v8): from a small creator when ranked ("New voice"). */
    @ColumnInfo(name = "is_new_voice", defaultValue = "0") val isNewVoice: Boolean = false,
    /** AI search only (v9): language tag, e.g. "hi" or "hi,en"; null when not known. */
    val lang: String? = null,
    /** AI search only (v9): true = judged by its content, false = ranked by title, null = saved before v1.1. */
    @ColumnInfo(name = "content_checked") val contentChecked: Boolean? = null
)

/** A saved result with its video's details (AI rows carry a reason, level and New voice). */
data class SearchResultRow(
    @Embedded val video: VideoEntity,
    val rank: Int,
    val reason: String?,
    val level: String?,
    @ColumnInfo(name = "is_new_voice") val isNewVoice: Boolean,
    @ColumnInfo(name = "content_checked") val contentChecked: Boolean? = null,
    val lang: String? = null
)
