package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.aladins.focustube.data.local.entity.RoadmapEntity
import dev.aladins.focustube.data.local.entity.RoadmapStageEntity
import dev.aladins.focustube.data.local.entity.RoadmapSummaryRow
import dev.aladins.focustube.data.local.entity.RoadmapVideoEntity
import dev.aladins.focustube.data.local.entity.RoadmapVideoRow
import kotlinx.coroutines.flow.Flow

/** Saved roadmaps, their stages and videos. */
@Dao
interface RoadmapDao {
    /** The persona's roadmaps, newest first, with stage counts. */
    @Query(
        "SELECT r.*, (SELECT COUNT(*) FROM roadmap_stage s WHERE s.roadmap_id = r.id) AS stage_count, " +
            "(SELECT COUNT(*) FROM roadmap_stage s WHERE s.roadmap_id = r.id AND s.done_at IS NOT NULL) " +
            "AS done_count " +
            "FROM roadmap r WHERE r.persona_id = :personaId ORDER BY r.created_at DESC, r.id DESC"
    )
    fun observeSummaries(personaId: Long): Flow<List<RoadmapSummaryRow>>

    @Query("SELECT * FROM roadmap WHERE id = :id")
    fun observe(id: Long): Flow<RoadmapEntity?>

    @Query("SELECT * FROM roadmap WHERE id = :id")
    suspend fun get(id: Long): RoadmapEntity?

    @Query("SELECT * FROM roadmap WHERE persona_id = :personaId AND topic_normalized = :topicNormalized")
    suspend fun findByTopic(personaId: Long, topicNormalized: String): RoadmapEntity?

    @Query("SELECT * FROM roadmap_stage WHERE roadmap_id = :roadmapId ORDER BY position")
    fun observeStages(roadmapId: Long): Flow<List<RoadmapStageEntity>>

    @Query("SELECT * FROM roadmap_stage WHERE roadmap_id = :roadmapId ORDER BY position")
    suspend fun stages(roadmapId: Long): List<RoadmapStageEntity>

    /** A roadmap's videos with their details, stage by stage, best first. */
    @Query(
        "SELECT video.*, rv.stage_position, rv.rank, rv.reason, rv.is_new_voice, rv.content_checked, rv.lang " +
            "FROM roadmap_video rv " +
            "JOIN video ON video.youtube_id = rv.video_id WHERE rv.roadmap_id = :roadmapId ORDER BY rv.stage_position, rv.rank"
    )
    fun observeVideos(roadmapId: Long): Flow<List<RoadmapVideoRow>>

    @Insert
    suspend fun insert(roadmap: RoadmapEntity): Long

    @Update
    suspend fun update(roadmap: RoadmapEntity)

    @Insert
    suspend fun insertStages(stages: List<RoadmapStageEntity>)

    @Insert
    suspend fun insertVideos(videos: List<RoadmapVideoEntity>)

    @Query("DELETE FROM roadmap_stage WHERE roadmap_id = :roadmapId")
    suspend fun deleteStages(roadmapId: Long)

    @Query("DELETE FROM roadmap_video WHERE roadmap_id = :roadmapId")
    suspend fun deleteVideos(roadmapId: Long)

    @Query("UPDATE roadmap_stage SET done_at = :doneAt WHERE roadmap_id = :roadmapId AND position = :position")
    suspend fun setDone(roadmapId: Long, position: Int, doneAt: Long?)

    /** Deletes a roadmap; its stages and videos go with it. */
    @Query("DELETE FROM roadmap WHERE id = :id")
    suspend fun delete(id: Long)

    /** Persona delete: removes all of the persona's `roadmap` rows (`roadmap_stage` and `roadmap_video` cascade). */
    @Query("DELETE FROM roadmap WHERE persona_id = :personaId")
    suspend fun deleteForPersona(personaId: Long)

    /** The persona's roadmap ids (their preference keys are cleared after a persona delete). */
    @Query("SELECT id FROM roadmap WHERE persona_id = :personaId")
    suspend fun roadmapIds(personaId: Long): List<Long>
}
