package dev.aladins.focustube.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Row in `content_score` (v9): how a video's content fits one context (a persona's goal, a roadmap
 * stage or an AI search), judged by OpenAI from its captions. [contextHash] names that context
 * (with the prompt version and model), so a score is asked for once. A persona table: deleted with
 * the persona; rows older than 30 days are dropped on app start.
 */
@Entity(
    tableName = "content_score",
    primaryKeys = ["persona_id", "video_id", "context_hash"],
    foreignKeys = [ForeignKey(entity = PersonaEntity::class, parentColumns = ["id"], childColumns = ["persona_id"])],
    indices = [Index("video_id"), Index("scored_at")]
)
data class ContentScoreEntity(
    @ColumnInfo(name = "persona_id") val personaId: Long,
    @ColumnInfo(name = "video_id") val videoId: String,
    @ColumnInfo(name = "context_hash") val contextHash: String,
    /** 0-100: how well the content fits the context. */
    val fit: Int,
    /** 0-100: whether the content delivers what the title promises. */
    val delivers: Int,
    /** BEGINNER, INTERMEDIATE or ADVANCED; null if OpenAI gave none. */
    val level: String?,
    val reason: String,
    /** Languages spoken, sorted codes ("en,hi"); "" when unknown. */
    val languages: String,
    @ColumnInfo(name = "scored_at") val scoredAt: Long
)
