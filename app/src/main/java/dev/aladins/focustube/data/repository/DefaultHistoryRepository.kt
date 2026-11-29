package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.dao.HistoryDao
import dev.aladins.focustube.data.local.database.TransactionRunner
import dev.aladins.focustube.data.local.entity.HistoryEntity
import dev.aladins.focustube.data.mapper.toDomain
import dev.aladins.focustube.data.mapper.toProgress
import dev.aladins.focustube.domain.model.HistoryEntry
import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.domain.repository.HistoryRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [HistoryRepository] on Room. Watched is sticky; the first watched time and the completed mark are kept. */
@Singleton
class DefaultHistoryRepository @Inject constructor(
    private val dao: HistoryDao,
    private val transaction: TransactionRunner
) : HistoryRepository {
    override fun observe(personaId: Long): Flow<List<HistoryEntry>> =
        dao.observe(personaId).map { rows -> rows.map { it.toDomain() } }

    override fun observeProgress(personaId: Long): Flow<Map<String, WatchProgress>> =
        dao.observeEntries(personaId).map { rows ->
            rows.associate {
                it.videoId to
                    it.toProgress()
            }
        }

    override fun observeWatchedIds(personaId: Long): Flow<Set<String>> = dao.observeWatchedIds(personaId).map {
        it.toSet()
    }

    override fun observeCompletedIds(personaId: Long): Flow<Set<String>> =
        dao.observeCompletedIds(personaId).map { it.toSet() }

    override fun observeHiddenIds(personaId: Long): Flow<Set<String>> = dao.observeHiddenIds(personaId).map {
        it.toSet()
    }

    override suspend fun getProgress(personaId: Long, videoId: String): WatchProgress? =
        dao.get(personaId, videoId)?.toProgress()

    override suspend fun save(personaId: Long, videoId: String, progress: WatchProgress, at: Instant) {
        val before = dao.get(personaId, videoId)
        val watched = before?.isWatched == true || progress.isWatched
        dao.upsert(
            HistoryEntity(
                personaId = personaId,
                videoId = videoId,
                lastWatchedAt = at.toEpochMilliseconds(),
                positionSec = progress.positionSeconds,
                durationSec = progress.durationSeconds,
                isWatched = watched,
                watchedAt = before?.watchedAt ?: if (watched) at.toEpochMilliseconds() else null,
                completedAt = before?.completedAt
            )
        )
    }

    override suspend fun markComplete(personaId: Long, videoId: String, durationSeconds: Long, at: Instant) {
        val millis = at.toEpochMilliseconds()
        transaction {
            if (dao.get(personaId, videoId) == null) {
                dao.upsert(
                    HistoryEntity(
                        personaId = personaId,
                        videoId = videoId,
                        lastWatchedAt = millis,
                        positionSec = 0,
                        durationSec = durationSeconds,
                        isWatched = false,
                        watchedAt = null,
                        completedAt = millis
                    )
                )
            } else {
                dao.setCompletedAt(personaId, videoId, millis)
            }
        }
    }

    override suspend fun undoComplete(personaId: Long, videoId: String) = transaction {
        val entry = dao.get(personaId, videoId) ?: return@transaction
        if (!entry.isWatched && entry.positionSec == 0L) {
            dao.delete(personaId, videoId)
        } else {
            dao.setCompletedAt(personaId, videoId, null)
        }
    }

    override suspend fun remove(personaId: Long, videoId: String) = dao.delete(personaId, videoId)

    override suspend fun restore(personaId: Long, entry: HistoryEntry) = dao.upsert(
        HistoryEntity(
            personaId = personaId,
            videoId = entry.video.id,
            lastWatchedAt = entry.lastWatchedAt.toEpochMilliseconds(),
            positionSec = entry.progress.positionSeconds,
            durationSec = entry.progress.durationSeconds,
            isWatched = entry.progress.isWatched,
            watchedAt = entry.watchedAt?.toEpochMilliseconds()
                ?: if (entry.progress.isWatched) entry.lastWatchedAt.toEpochMilliseconds() else null,
            completedAt = entry.completedAt?.toEpochMilliseconds()
        )
    )

    override suspend fun clear(personaId: Long) = dao.clear(personaId)
}
