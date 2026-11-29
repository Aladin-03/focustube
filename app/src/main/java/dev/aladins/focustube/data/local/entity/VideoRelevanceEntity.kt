package dev.aladins.focustube.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Row in `video_relevance` (since v5): how well a video fits a persona's goal, scored by OpenAI.
 * [goalHash] is the goal it was scored for; a different hash means the score is for an old goal.
 */
@Entity(
    tableName = "video_relevance",
    primaryKeys = ["persona_id", "video_id"],
    foreignKeys = [ForeignKey(entity = PersonaEntity::class, parentColumns = ["id"], childColumns = ["persona_id"])],
    indices = [Index("video_id")]
)
data class VideoRelevanceEntity(
    @ColumnInfo(name = "persona_id") val personaId: Long,
    @ColumnInfo(name = "video_id") val videoId: String,
    @ColumnInfo(name = "goal_hash") val goalHash: String,
    /** 0-100. */
    val score: Int,
    /** BEGINNER, INTERMEDIATE or ADVANCED; null if OpenAI gave none. */
    val level: String?,
    @ColumnInfo(name = "scored_at") val scoredAt: Long
)
