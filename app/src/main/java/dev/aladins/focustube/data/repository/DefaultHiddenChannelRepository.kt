package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.dao.HiddenChannelDao
import dev.aladins.focustube.data.local.entity.HiddenChannelEntity
import dev.aladins.focustube.data.mapper.toDomain
import dev.aladins.focustube.domain.model.HiddenChannel
import dev.aladins.focustube.domain.repository.HiddenChannelRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [HiddenChannelRepository] on Room. */
@Singleton
class DefaultHiddenChannelRepository @Inject constructor(private val dao: HiddenChannelDao, private val clock: Clock) :
    HiddenChannelRepository {
    override fun observe(personaId: Long): Flow<List<HiddenChannel>> =
        dao.observe(personaId).map { rows -> rows.map { it.toDomain() } }

    override fun observeIds(personaId: Long): Flow<Set<String>> =
        dao.observeIds(personaId).map { it.toSet() }.distinctUntilChanged()

    override suspend fun hide(personaId: Long, channelId: String) =
        dao.upsert(HiddenChannelEntity(personaId, channelId, clock.now().toEpochMilliseconds()))

    override suspend fun unhide(personaId: Long, channelId: String) = dao.delete(personaId, channelId)

    override suspend fun restore(personaId: Long, channelId: String, hiddenAt: Instant) =
        dao.upsert(HiddenChannelEntity(personaId, channelId, hiddenAt.toEpochMilliseconds()))
}
