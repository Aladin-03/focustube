package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Channel
import dev.aladins.focustube.domain.model.ChannelQuery
import dev.aladins.focustube.domain.model.FeedVideo
import dev.aladins.focustube.domain.model.Video
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Channels, each persona's own channel list, and their uploads. Cache first: YouTube is called to
 * find a channel, to check for new uploads, or for "More uploads".
 *
 * Channel details and uploads are a shared cache of public YouTube data (fetched once, whoever
 * follows). Following is per persona: adding or removing a channel in one persona never touches
 * another.
 */
interface ChannelRepository {
    /** Finds channels: a link or @handle costs 1 unit; words cost 101 (saved 30 days). */
    suspend fun find(query: ChannelQuery): AppResult<List<Channel>>

    fun observe(channelId: String): Flow<Channel?>

    /** Channels a persona follows, by name. */
    fun observeFollowed(personaId: Long): Flow<List<Channel>>

    /** Ids of the channels a persona follows (the Add channel screen's "Added" state). */
    fun observeFollowedIds(personaId: Long): Flow<Set<String>>

    /** Whether [personaId] follows [channelId]. */
    fun observeIsFollowed(personaId: Long, channelId: String): Flow<Boolean>

    /**
     * Feed candidates: uploads of the persona's channels published since [since], or scored at
     * least [minScore] for the persona (any age), newest first, each with its score if any. A
     * score counts as current when it was made for [goal].
     */
    fun observeFeedCandidates(personaId: Long, goal: String?, since: Instant, minScore: Int): Flow<List<FeedVideo>>

    /** Saved uploads of a channel, newest first. */
    fun observeUploads(channelId: String): Flow<List<Video>>

    /** When the persona's channels were last checked (newest check); null if never. */
    fun observeLastChecked(personaId: Long): Flow<Instant?>

    /**
     * Adds [channelId] to [personaId]'s channels (other personas are not touched). A channel with
     * no saved uploads gets its first page (2 units).
     */
    suspend fun follow(personaId: Long, channelId: String): AppResult<Unit>

    suspend fun unfollow(personaId: Long, channelId: String)

    /** Undo of [unfollow]: follows again with the original date. */
    suspend fun restoreFollow(personaId: Long, channelId: String, addedAt: Instant)

    /** When [personaId] started following [channelId], or null. */
    suspend fun followedSince(personaId: Long, channelId: String): Instant?

    /** Makes sure a channel's details and first uploads are saved (3 units if not). */
    suspend fun ensureChannel(channelId: String): AppResult<Unit>

    /**
     * Loads the channel's newest uploads up to [BACK_CATALOG_MAX] (2 units per 50, so at most 12),
     * once per channel and shared by every persona. Runs once at a time per channel: a second
     * call waits and then finds it done. Stops at an error (e.g. the daily limit) with what it has
     * saved; the next call carries on from there.
     */
    suspend fun loadBackCatalog(channelId: String): AppResult<Unit>

    /** The persona's channels whose back catalog isn't loaded yet. */
    suspend fun withoutBackCatalog(personaId: Long): List<String>

    /** Loads the channel's next page of uploads (2 units per 50). */
    suspend fun loadMoreUploads(channelId: String): AppResult<Unit>

    /** Channels followed by [personaId], or by any active persona when null. */
    suspend fun followedIds(personaId: Long?): List<String>

    /** Those of [channelIds] not checked since [cutoff]. */
    suspend fun checkedBefore(channelIds: List<String>, cutoff: Instant): List<String>

    /**
     * Checks [channelIds] for new uploads: 1 unit per channel, plus 1 per 50 new videos (batched
     * across channels). Returns how many new uploads were found.
     */
    suspend fun checkUploads(channelIds: List<String>): AppResult<Int>

    /** Drops channels nobody follows and channel searches, when older than 30 days. */
    suspend fun removeStale()

    /**
     * Saved uploads of the persona's channels mentioning [word] in the title or description (case
     * ignored), newest first, at most [limit]. Callers narrow further (AI search: every word).
     */
    suspend fun uploadsMentioning(personaId: Long, word: String, limit: Int): List<Video>

    companion object {
        /** Most uploads saved per channel by the back catalog (the channel page can load more). */
        const val BACK_CATALOG_MAX = 300
    }
}
