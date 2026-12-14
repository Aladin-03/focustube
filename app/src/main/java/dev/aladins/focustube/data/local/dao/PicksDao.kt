package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import dev.aladins.focustube.data.local.entity.PickBatchEntity
import dev.aladins.focustube.data.local.entity.PickEntity
import dev.aladins.focustube.data.local.entity.PickRow
import kotlinx.coroutines.flow.Flow

/** For you batches and their picks. */
@Dao
interface PicksDao {
    /** The persona's newest batch for content languages [languages] (stored codes), or null. */
    @Query(
        "SELECT * FROM pick_batch WHERE persona_id = :personaId AND languages = :languages " +
            "ORDER BY created_at DESC, id DESC LIMIT 1"
    )
    fun observeLatest(personaId: Long, languages: String): Flow<PickBatchEntity?>

    @Query("SELECT * FROM pick_batch WHERE id = :batchId")
    suspend fun batch(batchId: Long): PickBatchEntity?

    @Query("SELECT * FROM pick_batch WHERE persona_id = :personaId ORDER BY created_at DESC, id DESC LIMIT 1")
    suspend fun latest(personaId: Long): PickBatchEntity?

    /** A batch's picks with their videos, page by page, best first. */
    @Query(
        "SELECT video.*, p.rank, p.page, p.reason, p.level, p.is_new_voice, p.content_checked, p.lang FROM pick p " +
            "JOIN video ON video.youtube_id = p.video_id WHERE p.batch_id = :batchId ORDER BY p.page, p.rank"
    )
    fun observePicks(batchId: Long): Flow<List<PickRow>>

    @Insert
    suspend fun insertBatch(batch: PickBatchEntity): Long

    @Insert
    suspend fun insertPicks(picks: List<PickEntity>)

    /** Keeps the persona's [keep] newest batches; their picks go with the rest. */
    @Query(
        "DELETE FROM pick_batch WHERE persona_id = :personaId AND id NOT IN (" +
            "SELECT id FROM pick_batch WHERE persona_id = :personaId ORDER BY created_at DESC, id DESC LIMIT :keep)"
    )
    suspend fun keepNewest(personaId: Long, keep: Int): Int

    /** Video ids in the persona's [batches] newest batches. */
    @Query(
        "SELECT DISTINCT video_id FROM pick WHERE batch_id IN (" +
            "SELECT id FROM pick_batch WHERE persona_id = :personaId ORDER BY created_at DESC, id DESC LIMIT :batches)"
    )
    suspend fun recentVideoIds(personaId: Long, batches: Int): List<String>

    /** Batches made before [cutoff], for every persona. */
    @Query("DELETE FROM pick WHERE batch_id = :batchId AND page >= :fromPage")
    suspend fun deletePicksFrom(batchId: Long, fromPage: Int)

    @Query("DELETE FROM pick_batch WHERE created_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int

    /** Persona delete: removes all of the persona's `pick_batch` rows (its `pick` rows cascade). */
    @Query("DELETE FROM pick_batch WHERE persona_id = :personaId")
    suspend fun deleteForPersona(personaId: Long)
}
