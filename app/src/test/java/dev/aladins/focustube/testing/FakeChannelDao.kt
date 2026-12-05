package dev.aladins.focustube.testing

import dev.aladins.focustube.data.local.dao.ChannelDao
import dev.aladins.focustube.data.local.dao.RelevanceDao
import dev.aladins.focustube.data.local.entity.ChannelEntity
import dev.aladins.focustube.data.local.entity.ChannelRow
import dev.aladins.focustube.data.local.entity.ChannelSearchEntity
import dev.aladins.focustube.data.local.entity.ChannelUploadEntity
import dev.aladins.focustube.data.local.entity.FeedCandidateRow
import dev.aladins.focustube.data.local.entity.PersonaChannelEntity
import dev.aladins.focustube.data.local.entity.VideoEntity
import dev.aladins.focustube.data.local.entity.VideoRelevanceEntity
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.youtube.YouTubeDataSource
import dev.aladins.focustube.data.repository.DefaultChannelRepository
import dev.aladins.focustube.data.repository.DefaultRelevanceRepository
import dev.aladins.focustube.data.settings.KeyStatus
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.usecase.SyncChannelFeedUseCase
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

/** In-memory ChannelDao with the same rules as its SQL. [activePersonas] lists non-archived ids. */
class FakeChannelDao(
    private val videos: FakeVideoDao,
    private val activePersonas: () -> Set<Long> = { setOf(1L, 2L) }
) : ChannelDao {
    val channels = MutableStateFlow<Map<String, ChannelEntity>>(emptyMap())
    val follows = MutableStateFlow<List<PersonaChannelEntity>>(emptyList())
    val uploads = MutableStateFlow<List<ChannelUploadEntity>>(emptyList())
    private val searches = mutableMapOf<String, ChannelSearchEntity>()

    private fun latest(id: String) = uploads.value.filter { it.channelId == id }.maxOfOrNull { it.publishedAt }

    override fun observe(id: String): Flow<ChannelRow?> = combine(channels, uploads) { c, _ ->
        c[id]?.let { ChannelRow(it, latest(id)) }
    }

    override suspend fun get(id: String) = channels.value[id]

    override suspend fun getAll(ids: List<String>) = ids.mapNotNull { channels.value[it] }

    override fun observeFollowed(personaId: Long): Flow<List<ChannelRow>> = combine(channels, follows, uploads) {
            c,
            f,
            _
        ->
        f.filter {
            it.personaId == personaId
        }.mapNotNull { c[it.channelId] }.sortedBy { it.title.lowercase() }.map { ChannelRow(it, latest(it.youtubeId)) }
    }

    override fun observeFollowedIds(personaId: Long): Flow<List<String>> = follows.map { f ->
        f.filter { it.personaId == personaId }.map { it.channelId }
    }

    override fun observeIsFollowed(personaId: Long, channelId: String): Flow<Boolean> = follows.map { f ->
        f.any { it.personaId == personaId && it.channelId == channelId }
    }

    override suspend fun getFollow(personaId: Long, channelId: String) =
        follows.value.firstOrNull { it.personaId == personaId && it.channelId == channelId }

    /** Test helper: ids of personas that have [channelId]. */
    fun followers(channelId: String) = follows.value.filter {
        it.channelId == channelId
    }.map { it.personaId }

    /** Relevance rows by (persona, video), shared with [FakeRelevanceDao]. */
    val relevance = MutableStateFlow<Map<Pair<Long, String>, VideoRelevanceEntity>>(emptyMap())

    /** Uploads of the persona's channels, newest first, with their video rows. */
    fun personaUploads(personaId: Long): List<Pair<ChannelUploadEntity, VideoEntity>> {
        val mine = follows.value.filter { it.personaId == personaId }.map { it.channelId }.toSet()
        return uploads.value.filter { it.channelId in mine }.sortedByDescending { it.publishedAt }
            .mapNotNull { u -> videos.rows.value[u.videoId]?.let { u to it } }
    }

    override fun observeFeedCandidates(personaId: Long, since: Long, minScore: Int): Flow<List<FeedCandidateRow>> =
        combine(follows, uploads, videos.rows, relevance) { _, _, _, r ->
            personaUploads(personaId).mapNotNull { (u, v) ->
                val score = r[personaId to v.youtubeId]
                if (u.publishedAt >= since || (score != null && score.score >= minScore)) {
                    FeedCandidateRow(v, score?.score, score?.level, score?.goalHash)
                } else {
                    null
                }
            }
        }

    override suspend fun withoutBackCatalog(personaId: Long): List<String> = follows.value
        .filter { it.personaId == personaId }
        .mapNotNull { channels.value[it.channelId] }
        .filter { it.backCatalogAt == null }
        .map { it.youtubeId }

    override suspend fun setBackCatalogAt(id: String, at: Long) = channels.update { m ->
        m[id]?.let { m + (id to it.copy(backCatalogAt = at)) } ?: m
    }

    override fun observeUploads(channelId: String): Flow<List<VideoEntity>> = combine(uploads, videos.rows) { u, v ->
        u.filter { it.channelId == channelId }.sortedByDescending { it.publishedAt }.mapNotNull { v[it.videoId] }
    }

    override fun observeLastChecked(personaId: Long): Flow<Long?> = combine(channels, follows) { c, f ->
        f.filter { it.personaId == personaId }.mapNotNull { c[it.channelId]?.lastCheckedAt }.maxOrNull()
    }

    override suspend fun followedIds(personaId: Long) = follows.value.filter {
        it.personaId == personaId
    }.map { it.channelId }

    override suspend fun followedIdsOfActivePersonas() = follows.value.filter {
        it.personaId in activePersonas()
    }.map { it.channelId }.distinct()

    override suspend fun uploadsMatching(personaId: Long, pattern: String, limit: Int): List<VideoEntity> {
        val word = pattern.trim('%').lowercase()
        return personaUploads(personaId).map { it.second }
            .filter { word in it.title.lowercase() || word in it.description.lowercase() }
            .take(limit)
    }

    override suspend fun uploadIds(channelId: String) = uploads.value.filter {
        it.channelId == channelId
    }.map { it.videoId }

    override suspend fun insertIgnore(channel: ChannelEntity) = channels.update {
        if (channel.youtubeId in
            it
        ) {
            it
        } else {
            it + (channel.youtubeId to channel)
        }
    }

    override suspend fun updateDetails(
        id: String,
        title: String,
        handle: String?,
        avatarUrl: String?,
        subscriberCount: Long?,
        videoCount: Long?,
        uploads: String,
        fetchedAt: Long
    ) = channels.update { m ->
        m[id]?.let {
            m +
                (
                    id to
                        it.copy(
                            title = title,
                            handle = handle,
                            avatarUrl = avatarUrl,
                            subscriberCount = subscriberCount,
                            videoCount = videoCount,
                            uploadsPlaylistId = uploads,
                            fetchedAt = fetchedAt
                        )
                    )
        }
            ?: m
    }

    override suspend fun setNextToken(id: String, token: String?) =
        channels.update { m -> m[id]?.let { m + (id to it.copy(uploadsNextToken = token)) } ?: m }

    override suspend fun setLastChecked(ids: List<String>, at: Long) =
        channels.update { m -> m.mapValues { (k, v) -> if (k in ids) v.copy(lastCheckedAt = at) else v } }

    override suspend fun insertUploads(uploads: List<ChannelUploadEntity>) = this.uploads.update { list ->
        list + uploads.filter { u -> list.none { it.channelId == u.channelId && it.videoId == u.videoId } }
    }

    override suspend fun follow(follow: PersonaChannelEntity) = follows.update { list ->
        if (list.any {
                it.personaId ==
                    follow.personaId &&
                    it.channelId == follow.channelId
            }
        ) {
            list
        } else {
            list + follow
        }
    }

    override suspend fun upsertFollow(follow: PersonaChannelEntity) = follows.update { list ->
        list.filterNot {
            it.personaId ==
                follow.personaId &&
                it.channelId == follow.channelId
        } +
            follow
    }

    override suspend fun unfollow(personaId: Long, channelId: String) =
        follows.update { list -> list.filterNot { it.personaId == personaId && it.channelId == channelId } }

    override suspend fun getSearch(query: String) = searches[query]

    override suspend fun saveSearch(search: ChannelSearchEntity) {
        searches[search.queryNormalized] = search
    }

    override suspend fun deleteUnfollowedOlderThan(cutoff: Long): Int {
        val followed = follows.value.map { it.channelId }.toSet()
        val drop = channels.value.values.filter {
            it.fetchedAt < cutoff && it.youtubeId !in followed
        }.map { it.youtubeId }.toSet()
        channels.update { it - drop }
        uploads.update { list -> list.filterNot { it.channelId in drop } }
        return drop.size
    }

    override suspend fun deleteSearchesOlderThan(cutoff: Long): Int {
        val old = searches.values.filter { it.createdAt < cutoff }.map { it.queryNormalized }
        old.forEach { searches.remove(it) }
        return old.size
    }

    override suspend fun deleteForPersona(personaId: Long) = follows.update { list ->
        list.filterNot {
            it.personaId ==
                personaId
        }
    }
}

/**
 * The real channel and relevance repositories on in-memory DAOs, [api] for YouTube and [openAi]
 * for OpenAI (with a saved key unless [openAiKey] is null).
 */
class ChannelTestRig(
    val api: FakeYouTubeApi = FakeYouTubeApi(),
    clock: Clock = Clock.System,
    activePersonas: () -> Set<Long> = { setOf(1L, 2L) },
    val openAi: FakeOpenAiApi = FakeOpenAiApi(FakeOpenAiApi.scoreByKeywords()),
    openAiKey: String? = "test-openai-key"
) {
    private val json = Json { ignoreUnknownKeys = true }
    val videoDao = FakeVideoDao()
    val dao = FakeChannelDao(videoDao, activePersonas)
    val relevanceDao = FakeRelevanceDao(dao)
    val store = FakeSettingsStore(openAiKey)
    val repository =
        DefaultChannelRepository(
            dao = dao,
            videoDao = videoDao,
            youTube = YouTubeDataSource(api, json, KeyStatus()),
            transaction = DirectTransactionRunner,
            clock = clock
        )
    val relevance = DefaultRelevanceRepository(relevanceDao, OpenAiDataSource(openAi, store, json, KeyStatus()), clock)

    /** The feed sync over this rig's repositories; background runs go to [scope]. */
    fun sync(
        personas: PersonaRepository,
        settings: SettingsRepository,
        scope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined)
    ) = SyncChannelFeedUseCase(repository, relevance, personas, settings, scope)
}

/** A ChannelRepository for tests that don't care about channels. */
fun fakeChannelRepository() = ChannelTestRig().repository

/** In-memory RelevanceDao over [channels] (follows, uploads, videos and the relevance rows). */
class FakeRelevanceDao(private val channels: FakeChannelDao) : RelevanceDao {
    override fun observe(personaId: Long): Flow<List<VideoRelevanceEntity>> =
        channels.relevance.map { m -> m.values.filter { it.personaId == personaId } }

    private fun pending(personaId: Long, goalHash: String) = channels.personaUploads(personaId).map { it.second }
        .filter { channels.relevance.value[personaId to it.youtubeId]?.goalHash != goalHash }

    override suspend fun unscored(personaId: Long, goalHash: String, limit: Int): List<VideoEntity> =
        pending(personaId, goalHash).take(limit)

    override suspend fun countUnscored(personaId: Long, goalHash: String): Int = pending(personaId, goalHash).size

    override suspend fun upsert(rows: List<VideoRelevanceEntity>) =
        channels.relevance.update { m -> m + rows.associateBy { it.personaId to it.videoId } }

    override suspend fun deleteOrphans(): Int = 0

    override suspend fun deleteForPersona(personaId: Long) =
        channels.relevance.update { map -> map.filterKeys { it.first != personaId } }
}
