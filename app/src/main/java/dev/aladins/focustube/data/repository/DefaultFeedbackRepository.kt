package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.dao.FeedbackDao
import dev.aladins.focustube.data.local.entity.FeedbackEntity
import dev.aladins.focustube.data.mapper.toDomain
import dev.aladins.focustube.data.mapper.toStored
import dev.aladins.focustube.data.mapper.toThumb
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.repository.FeedbackRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [FeedbackRepository] on Room. */
@Singleton
class DefaultFeedbackRepository @Inject constructor(private val dao: FeedbackDao, private val clock: Clock) :
    FeedbackRepository {
    override fun observe(personaId: Long): Flow<Map<String, Thumb>> = dao.observe(personaId).map { rows ->
        rows.mapNotNull { row -> row.type.toThumb()?.let { row.videoId to it } }.toMap()
    }

    override fun observeThumbsDown(personaId: Long): Flow<Set<String>> =
        observe(personaId).map { thumbs -> thumbs.filterValues { it == Thumb.Down }.keys }.distinctUntilChanged()

    override suspend fun get(personaId: Long, videoId: String): Thumb? = dao.get(personaId, videoId)?.type?.toThumb()

    override suspend fun set(personaId: Long, videoId: String, channelId: String, thumb: Thumb?) {
        if (thumb == null) {
            dao.delete(personaId, videoId)
        } else {
            dao.upsert(
                FeedbackEntity(personaId, videoId, channelId, thumb.toStored(), clock.now().toEpochMilliseconds())
            )
        }
    }

    override suspend fun summary(personaId: Long, limit: Int): FeedbackSummary = FeedbackSummary(
        liked = dao.recentVideos(personaId, Thumb.Up.toStored(), limit).map { it.toDomain() },
        disliked = dao.recentVideos(personaId, Thumb.Down.toStored(), limit).map { it.toDomain() }
    )
}
