package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.aladins.focustube.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.Flow

/** Video details. */
@Dao
interface VideoDao {
    @Upsert
    suspend fun upsertAll(videos: List<VideoEntity>)

    @Query("SELECT * FROM video WHERE youtube_id = :id")
    fun observe(id: String): Flow<VideoEntity?>

    @Query("SELECT * FROM video WHERE youtube_id = :id")
    suspend fun get(id: String): VideoEntity?

    /**
     * Drops old details nothing uses: not in a saved search, not in any persona's Watch later or
     * History, not in a saved picks batch or roadmap, not one of a persona's last 20 thumbs up or 20 thumbs
     * down (they feed the next Refresh), not summarised (v9; a summary lives 30 days), and not an upload of a followed channel (archived personas
     * included, so restoring one brings everything back). Older thumbs keep only their ids.
     */
    @Query(
        "DELETE FROM video WHERE fetched_at < :cutoff " +
            "AND youtube_id NOT IN (SELECT video_id FROM search_result) " +
            "AND youtube_id NOT IN (SELECT video_id FROM watch_later) " +
            "AND youtube_id NOT IN (SELECT video_id FROM history) " +
            "AND youtube_id NOT IN (SELECT video_id FROM pick) " +
            "AND youtube_id NOT IN (SELECT video_id FROM roadmap_video) " +
            "AND youtube_id NOT IN (SELECT video_id FROM video_summary) " +
            "AND youtube_id NOT IN ($RECENT_FEEDBACK) " +
            "AND youtube_id NOT IN (SELECT cu.video_id FROM channel_upload cu JOIN persona_channel pc ON pc.channel_id = cu.channel_id)"
    )
    suspend fun deleteUnusedOlderThan(cutoff: Long): Int

    /**
     * Ids of kept videos whose details were fetched before [cutoff] and are worth refreshing:
     * Watch later, History, roadmap videos, each persona's last 20 thumbs up and 20 thumbs down, and uploads of
     * followed channels published since [uploadsSince]. Picked videos are not refreshed (batches
     * turn over within 30 days). The
     * older back catalog is kept but not refreshed (titles and lengths don't change; only view
     * counts drift).
     */
    @Query(
        "SELECT youtube_id FROM video WHERE fetched_at < :cutoff AND (" +
            "youtube_id IN (SELECT video_id FROM watch_later) OR youtube_id IN (SELECT video_id FROM history) " +
            "OR youtube_id IN ($RECENT_FEEDBACK) OR youtube_id IN (SELECT video_id FROM roadmap_video) " +
            "OR youtube_id IN (SELECT cu.video_id FROM channel_upload cu " +
            "JOIN persona_channel pc ON pc.channel_id = cu.channel_id WHERE cu.published_at >= :uploadsSince))"
    )
    suspend fun keptIdsFetchedBefore(cutoff: Long, uploadsSince: Long): List<String>

    companion object {
        /** How many thumbs of each kind per persona feed the next Refresh (and keep their videos). */
        const val FEEDBACK_KEPT = 20

        /** Video ids of each persona's last [FEEDBACK_KEPT] thumbs up and [FEEDBACK_KEPT] thumbs down. */
        private const val RECENT_FEEDBACK =
            "SELECT f.video_id FROM feedback f WHERE f.video_id IN (SELECT f2.video_id FROM feedback f2 " +
                "WHERE f2.persona_id = f.persona_id AND f2.type = f.type ORDER BY f2.at DESC LIMIT $FEEDBACK_KEPT)"
    }
}
