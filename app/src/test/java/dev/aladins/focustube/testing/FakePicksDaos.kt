package dev.aladins.focustube.testing

import dev.aladins.focustube.data.local.dao.FeedbackDao
import dev.aladins.focustube.data.local.dao.HiddenChannelDao
import dev.aladins.focustube.data.local.dao.PicksDao
import dev.aladins.focustube.data.local.entity.FeedbackEntity
import dev.aladins.focustube.data.local.entity.HiddenChannelEntity
import dev.aladins.focustube.data.local.entity.HiddenChannelRow
import dev.aladins.focustube.data.local.entity.PickBatchEntity
import dev.aladins.focustube.data.local.entity.PickEntity
import dev.aladins.focustube.data.local.entity.PickRow
import dev.aladins.focustube.data.local.entity.VideoEntity
import dev.aladins.focustube.data.repository.DefaultFeedbackRepository
import dev.aladins.focustube.data.repository.DefaultHiddenChannelRepository
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory [PicksDao]; pick videos come from [videos]. */
class FakePicksDao(private val videos: FakeVideoDao) : PicksDao {
    val batches = MutableStateFlow<List<PickBatchEntity>>(emptyList())
    val picks = MutableStateFlow<List<PickEntity>>(emptyList())
    private var nextId = 1L

    private fun newestFirst(personaId: Long, list: List<PickBatchEntity>) = list.filter {
        it.personaId == personaId
    }.sortedWith(compareByDescending<PickBatchEntity> { it.createdAt }.thenByDescending { it.id })

    override fun observeLatest(personaId: Long, languages: String): Flow<PickBatchEntity?> = batches.map {
        newestFirst(personaId, it).firstOrNull { batch -> batch.languages == languages }
    }

    override suspend fun batch(batchId: Long): PickBatchEntity? = batches.value.firstOrNull { it.id == batchId }

    override suspend fun latest(personaId: Long): PickBatchEntity? = newestFirst(personaId, batches.value).firstOrNull()

    override fun observePicks(batchId: Long): Flow<List<PickRow>> = combine(picks, videos.rows) { all, rows ->
        all.filter { it.batchId == batchId }.sortedWith(compareBy({ it.page }, { it.rank })).mapNotNull { p ->
            rows[p.videoId]?.let {
                PickRow(it, p.rank, p.page, p.reason, p.level, p.isNewVoice, p.contentChecked, p.lang)
            }
        }
    }

    override suspend fun insertBatch(batch: PickBatchEntity): Long {
        val id = nextId++
        batches.update { it + batch.copy(id = id) }
        return id
    }

    override suspend fun deletePicksFrom(batchId: Long, fromPage: Int) {
        picks.update { all -> all.filterNot { it.batchId == batchId && it.page >= fromPage } }
    }

    override suspend fun insertPicks(picks: List<PickEntity>) = this.picks.update { it + picks }

    override suspend fun keepNewest(personaId: Long, keep: Int): Int {
        val drop = newestFirst(personaId, batches.value).drop(keep).map { it.id }.toSet()
        delete(drop)
        return drop.size
    }

    override suspend fun recentVideoIds(personaId: Long, batches: Int): List<String> {
        val ids = newestFirst(personaId, this.batches.value).take(batches).map { it.id }.toSet()
        return picks.value.filter { it.batchId in ids }.map { it.videoId }.distinct()
    }

    override suspend fun deleteOlderThan(cutoff: Long): Int {
        val drop = batches.value.filter { it.createdAt < cutoff }.map { it.id }.toSet()
        delete(drop)
        return drop.size
    }

    private fun delete(ids: Set<Long>) {
        batches.update { list -> list.filterNot { it.id in ids } }
        picks.update { list -> list.filterNot { it.batchId in ids } }
    }

    override suspend fun deleteForPersona(personaId: Long) {
        val ids = batches.value.filter { it.personaId == personaId }.map { it.id }.toSet()
        batches.update { list -> list.filterNot { it.id in ids } }
        picks.update { list -> list.filterNot { it.batchId in ids } } // the cascade
    }
}

/** In-memory [FeedbackDao]; videos come from [videos]. */
class FakeFeedbackDao(private val videos: FakeVideoDao) : FeedbackDao {
    val rows = MutableStateFlow<Map<Pair<Long, String>, FeedbackEntity>>(emptyMap())

    override fun observe(personaId: Long): Flow<List<FeedbackEntity>> = rows.map { m ->
        m.values.filter {
            it.personaId ==
                personaId
        }
    }

    override suspend fun get(personaId: Long, videoId: String): FeedbackEntity? = rows.value[personaId to videoId]

    override suspend fun upsert(feedback: FeedbackEntity) = rows.update {
        it +
            ((feedback.personaId to feedback.videoId) to feedback)
    }

    override suspend fun delete(personaId: Long, videoId: String) = rows.update { it - (personaId to videoId) }

    override suspend fun recentVideos(personaId: Long, type: String, limit: Int): List<VideoEntity> =
        rows.value.values.filter { it.personaId == personaId && it.type == type }
            .sortedByDescending { it.at }
            .mapNotNull { videos.rows.value[it.videoId] }
            .take(limit)

    override suspend fun deleteForPersona(personaId: Long) = rows.update { map ->
        map.filterKeys { it.first != personaId }
    }
}

/** In-memory [HiddenChannelDao]; names come from [channels]. */
class FakeHiddenChannelDao(private val channels: FakeChannelDao) : HiddenChannelDao {
    val rows = MutableStateFlow<Map<Pair<Long, String>, HiddenChannelEntity>>(emptyMap())

    override fun observe(personaId: Long): Flow<List<HiddenChannelRow>> = combine(rows, channels.channels) { m, saved ->
        m.values.filter { it.personaId == personaId }.sortedByDescending { it.at }.map {
            HiddenChannelRow(it.channelId, it.at, saved[it.channelId]?.title, saved[it.channelId]?.avatarUrl)
        }
    }

    override fun observeIds(personaId: Long): Flow<List<String>> =
        rows.map { m -> m.values.filter { it.personaId == personaId }.map { it.channelId } }

    override suspend fun upsert(hidden: HiddenChannelEntity) = rows.update {
        it +
            ((hidden.personaId to hidden.channelId) to hidden)
    }

    override suspend fun delete(personaId: Long, channelId: String) = rows.update { it - (personaId to channelId) }

    override suspend fun deleteForPersona(personaId: Long) = rows.update { map ->
        map.filterKeys { it.first != personaId }
    }
}

/** The real feedback repository over fake DAOs (unit tests that only need thumbs). */
fun feedbackRepository(videos: FakeVideoDao = FakeVideoDao(), clock: Clock = Clock.System) =
    DefaultFeedbackRepository(FakeFeedbackDao(videos), clock)

/** The real hidden-channel repository over fake DAOs; channel names come from [channels]. */
fun hiddenChannelRepository(channels: FakeChannelDao = ChannelTestRig().dao, clock: Clock = Clock.System) =
    DefaultHiddenChannelRepository(FakeHiddenChannelDao(channels), clock)
