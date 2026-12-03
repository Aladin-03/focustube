package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.aladins.focustube.data.local.entity.ChannelEntity
import dev.aladins.focustube.data.local.entity.ChannelRow
import dev.aladins.focustube.data.local.entity.ChannelSearchEntity
import dev.aladins.focustube.data.local.entity.ChannelUploadEntity
import dev.aladins.focustube.data.local.entity.FeedCandidateRow
import dev.aladins.focustube.data.local.entity.PersonaChannelEntity
import dev.aladins.focustube.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.Flow

/** Channels, each persona's follows, their uploads, and saved channel searches. */
@Dao
interface ChannelDao {
    @Query(
        "SELECT channel.*, (SELECT MAX(published_at) FROM channel_upload WHERE channel_id = channel.youtube_id) " +
            "AS latest_upload_at FROM channel WHERE youtube_id = :id"
    )
    fun observe(id: String): Flow<ChannelRow?>

    @Query("SELECT * FROM channel WHERE youtube_id = :id")
    suspend fun get(id: String): ChannelEntity?

    @Query("SELECT * FROM channel WHERE youtube_id IN (:ids)")
    suspend fun getAll(ids: List<String>): List<ChannelEntity>

    @Query(
        "SELECT channel.*, (SELECT MAX(published_at) FROM channel_upload WHERE channel_id = channel.youtube_id) " +
            "AS latest_upload_at FROM persona_channel pc JOIN channel ON channel.youtube_id = pc.channel_id " +
            "WHERE pc.persona_id = :personaId ORDER BY channel.title COLLATE NOCASE"
    )
    fun observeFollowed(personaId: Long): Flow<List<ChannelRow>>

    @Query("SELECT channel_id FROM persona_channel WHERE persona_id = :personaId")
    fun observeFollowedIds(personaId: Long): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM persona_channel WHERE persona_id = :personaId AND channel_id = :channelId)")
    fun observeIsFollowed(personaId: Long, channelId: String): Flow<Boolean>

    @Query("SELECT * FROM persona_channel WHERE persona_id = :personaId AND channel_id = :channelId")
    suspend fun getFollow(personaId: Long, channelId: String): PersonaChannelEntity?

    /**
     * Uploads of the persona's channels published since [since], or scored at least [minScore]
     * for this persona (any age), newest first, with the persona's score if any.
     */
    @Query(
        "SELECT video.*, r.score, r.level, r.goal_hash FROM persona_channel pc " +
            "JOIN channel_upload cu ON cu.channel_id = pc.channel_id " +
            "JOIN video ON video.youtube_id = cu.video_id " +
            "LEFT JOIN video_relevance r ON r.persona_id = pc.persona_id AND r.video_id = cu.video_id " +
            "WHERE pc.persona_id = :personaId AND (cu.published_at >= :since OR r.score >= :minScore) " +
            "ORDER BY cu.published_at DESC"
    )
    fun observeFeedCandidates(personaId: Long, since: Long, minScore: Int): Flow<List<FeedCandidateRow>>

    @Query(
        "SELECT video.* FROM channel_upload cu JOIN video ON video.youtube_id = cu.video_id " +
            "WHERE cu.channel_id = :channelId ORDER BY cu.published_at DESC"
    )
    fun observeUploads(channelId: String): Flow<List<VideoEntity>>

    @Query(
        "SELECT MAX(channel.last_checked_at) FROM persona_channel pc " +
            "JOIN channel ON channel.youtube_id = pc.channel_id " +
            "WHERE pc.persona_id = :personaId"
    )
    fun observeLastChecked(personaId: Long): Flow<Long?>

    @Query("SELECT channel_id FROM persona_channel WHERE persona_id = :personaId")
    suspend fun followedIds(personaId: Long): List<String>

    /** Channels followed by at least one active (not archived) persona. */
    @Query(
        "SELECT DISTINCT pc.channel_id FROM persona_channel pc JOIN persona p ON p.id = pc.persona_id " +
            "WHERE p.archived_at IS NULL"
    )
    suspend fun followedIdsOfActivePersonas(): List<String>

    /**
     * Saved uploads of the persona's channels whose title or description contains [pattern] (a LIKE
     * pattern, "%word%"; ASCII case is ignored), newest first, at most [limit].
     */
    @Query(
        "SELECT video.* FROM persona_channel pc JOIN channel_upload cu ON cu.channel_id = pc.channel_id " +
            "JOIN video ON video.youtube_id = cu.video_id WHERE pc.persona_id = :personaId " +
            "AND (video.title LIKE :pattern OR video.description LIKE :pattern) ORDER BY cu.published_at DESC LIMIT :limit"
    )
    suspend fun uploadsMatching(personaId: Long, pattern: String, limit: Int): List<VideoEntity>

    @Query("SELECT video_id FROM channel_upload WHERE channel_id = :channelId")
    suspend fun uploadIds(channelId: String): List<String>

    /** The persona's channels whose back catalog hasn't been loaded yet. */
    @Query(
        "SELECT channel.youtube_id FROM persona_channel pc JOIN channel ON channel.youtube_id = pc.channel_id " +
            "WHERE pc.persona_id = :personaId AND channel.back_catalog_at IS NULL"
    )
    suspend fun withoutBackCatalog(personaId: Long): List<String>

    @Query("UPDATE channel SET back_catalog_at = :at WHERE youtube_id = :id")
    suspend fun setBackCatalogAt(id: String, at: Long)

    /** Saves new channels; for known ones only the details change (paging and check times stay). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(channel: ChannelEntity)

    @Query(
        "UPDATE channel SET title = :title, handle = :handle, avatar_url = :avatarUrl, " +
            "subscriber_count = :subscriberCount, video_count = :videoCount, uploads_playlist_id = :uploads, " +
            "fetched_at = :fetchedAt WHERE youtube_id = :id"
    )
    suspend fun updateDetails(
        id: String,
        title: String,
        handle: String?,
        avatarUrl: String?,
        subscriberCount: Long?,
        videoCount: Long?,
        uploads: String,
        fetchedAt: Long
    )

    @Transaction
    suspend fun upsertDetails(channels: List<ChannelEntity>) {
        channels.forEach { c ->
            insertIgnore(c)
            updateDetails(
                c.youtubeId,
                c.title,
                c.handle,
                c.avatarUrl,
                c.subscriberCount,
                c.videoCount,
                c.uploadsPlaylistId,
                c.fetchedAt
            )
        }
    }

    @Query("UPDATE channel SET uploads_next_token = :token WHERE youtube_id = :id")
    suspend fun setNextToken(id: String, token: String?)

    @Query("UPDATE channel SET last_checked_at = :at WHERE youtube_id IN (:ids)")
    suspend fun setLastChecked(ids: List<String>, at: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUploads(uploads: List<ChannelUploadEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun follow(follow: PersonaChannelEntity)

    @Upsert
    suspend fun upsertFollow(follow: PersonaChannelEntity)

    @Query("DELETE FROM persona_channel WHERE persona_id = :personaId AND channel_id = :channelId")
    suspend fun unfollow(personaId: Long, channelId: String)

    @Query("SELECT * FROM channel_search WHERE query_normalized = :query")
    suspend fun getSearch(query: String): ChannelSearchEntity?

    @Upsert
    suspend fun saveSearch(search: ChannelSearchEntity)

    /**
     * Channels nobody follows or hides, fetched before [cutoff] (their uploads go with them). Hidden
     * channels keep their row so the edit persona screen can name them.
     */
    @Query(
        "DELETE FROM channel WHERE fetched_at < :cutoff " +
            "AND youtube_id NOT IN (SELECT channel_id FROM persona_channel) " +
            "AND youtube_id NOT IN (SELECT channel_id FROM hidden_channel)"
    )
    suspend fun deleteUnfollowedOlderThan(cutoff: Long): Int

    @Query("DELETE FROM channel_search WHERE created_at < :cutoff")
    suspend fun deleteSearchesOlderThan(cutoff: Long): Int

    /** Persona delete: removes all of the persona's `persona_channel` rows (its channel list; the shared channels stay). */
    @Query("DELETE FROM persona_channel WHERE persona_id = :personaId")
    suspend fun deleteForPersona(personaId: Long)
}
