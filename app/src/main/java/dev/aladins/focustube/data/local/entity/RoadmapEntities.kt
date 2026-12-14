package dev.aladins.focustube.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Row in `roadmap` (since v7): a saved roadmap. One per persona and topic ([topicNormalized]:
 * trimmed, single spaces, lower case). [regions] are ISO codes in the order used ("US,GB").
 */
@Entity(
    tableName = "roadmap",
    foreignKeys = [ForeignKey(entity = PersonaEntity::class, parentColumns = ["id"], childColumns = ["persona_id"])],
    indices = [Index(value = ["persona_id", "topic_normalized"], unique = true)]
)
data class RoadmapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "persona_id") val personaId: Long,
    val topic: String,
    @ColumnInfo(name = "topic_normalized") val topicNormalized: String,
    val regions: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "built_at") val builtAt: Long,
    /** Content languages it was built for (v9): sorted codes, "en" by default. */
    @ColumnInfo(defaultValue = "en") val languages: String = "en"
)

/** Row in `roadmap_stage` (since v7): stage [position] (0 first) of a roadmap; deleted with it. */
@Entity(
    tableName = "roadmap_stage",
    primaryKeys = ["roadmap_id", "position"],
    foreignKeys = [
        ForeignKey(
            entity = RoadmapEntity::class,
            parentColumns = ["id"],
            childColumns = ["roadmap_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class RoadmapStageEntity(
    @ColumnInfo(name = "roadmap_id") val roadmapId: Long,
    val position: Int,
    /** INTRO, BEGINNER, INTERMEDIATE, ADVANCED or PRO. */
    val name: String,
    @ColumnInfo(name = "learn_line") val learnLine: String,
    /** When the persona ticked it Done; null while not done. */
    @ColumnInfo(name = "done_at") val doneAt: Long?
)

/**
 * Row in `roadmap_video` (since v7): a video choice in stage [stagePosition], [rank] 0 first. A
 * video is in one stage only. [isNewVoice]: from a small creator when the roadmap was built.
 */
@Entity(
    tableName = "roadmap_video",
    primaryKeys = ["roadmap_id", "video_id"],
    foreignKeys = [
        ForeignKey(
            entity = RoadmapEntity::class,
            parentColumns = ["id"],
            childColumns = ["roadmap_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("video_id")]
)
data class RoadmapVideoEntity(
    @ColumnInfo(name = "roadmap_id") val roadmapId: Long,
    @ColumnInfo(name = "video_id") val videoId: String,
    @ColumnInfo(name = "stage_position") val stagePosition: Int,
    val rank: Int,
    val reason: String,
    @ColumnInfo(name = "is_new_voice") val isNewVoice: Boolean,
    /** Language tag (v9), e.g. "hi" or "hi,en"; null when not known. */
    val lang: String? = null,
    /** v9: true = judged by its content, false = ranked by title, null = saved before v1.1. */
    @ColumnInfo(name = "content_checked") val contentChecked: Boolean? = null
)

/** A roadmap video with its details. */
data class RoadmapVideoRow(
    @Embedded val video: VideoEntity,
    @ColumnInfo(name = "stage_position") val stagePosition: Int,
    val rank: Int,
    val reason: String,
    @ColumnInfo(name = "is_new_voice") val isNewVoice: Boolean,
    @ColumnInfo(name = "content_checked") val contentChecked: Boolean? = null,
    val lang: String? = null
)

/** A roadmap in the list: how many stages it has and how many are done. */
data class RoadmapSummaryRow(
    @Embedded val roadmap: RoadmapEntity,
    @ColumnInfo(name = "stage_count") val stageCount: Int,
    @ColumnInfo(name = "done_count") val doneCount: Int
)
