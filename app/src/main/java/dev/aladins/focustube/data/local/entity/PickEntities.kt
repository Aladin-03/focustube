package dev.aladins.focustube.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Row in `pick_batch` (since v6): one Refresh of For you. [regions] are ISO codes in the persona's
 * order ("US,GB"), [goalHash] is `GoalHash.forGoal` of the goal it was made for, [phrases] the
 * search phrases used (JSON array). The last 3 per persona are kept.
 */
@Entity(
    tableName = "pick_batch",
    foreignKeys = [ForeignKey(entity = PersonaEntity::class, parentColumns = ["id"], childColumns = ["persona_id"])],
    indices = [Index("persona_id")]
)
data class PickBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "persona_id") val personaId: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    val regions: String,
    @ColumnInfo(name = "goal_hash") val goalHash: String,
    val phrases: String,
    /** Content languages it was built for (v9): sorted codes, "en" by default. */
    @ColumnInfo(defaultValue = "en") val languages: String = "en"
)

/**
 * Row in `pick` (since v6): a video in a batch, deleted with its batch. [rank] is its place in the
 * whole batch (0 first), [page] the page of 12 it is shown on (0, 1, 2).
 */
@Entity(
    tableName = "pick",
    primaryKeys = ["batch_id", "video_id"],
    foreignKeys = [
        ForeignKey(
            entity = PickBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batch_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("video_id")]
)
data class PickEntity(
    @ColumnInfo(name = "batch_id") val batchId: Long,
    @ColumnInfo(name = "video_id") val videoId: String,
    val rank: Int,
    val page: Int,
    val reason: String,
    /** BEGINNER, INTERMEDIATE or ADVANCED; null if OpenAI gave none. */
    val level: String?,
    @ColumnInfo(name = "is_new_voice") val isNewVoice: Boolean,
    /** Language tag (v9), e.g. "hi" or "hi,en"; null when not known. */
    val lang: String? = null,
    /** v9: true = judged by its content, false = ranked by title only, null = saved before v1.1. */
    @ColumnInfo(name = "content_checked") val contentChecked: Boolean? = null
)

/** A pick with its video's details. */
data class PickRow(
    @Embedded val video: VideoEntity,
    val rank: Int,
    val page: Int,
    val reason: String,
    val level: String?,
    @ColumnInfo(name = "is_new_voice") val isNewVoice: Boolean,
    @ColumnInfo(name = "content_checked") val contentChecked: Boolean? = null,
    val lang: String? = null
)
