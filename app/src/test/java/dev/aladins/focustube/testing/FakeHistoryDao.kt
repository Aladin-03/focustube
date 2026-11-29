package dev.aladins.focustube.testing

import dev.aladins.focustube.data.local.dao.HistoryDao
import dev.aladins.focustube.data.local.entity.HistoryEntity
import dev.aladins.focustube.data.local.entity.HistoryRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory HistoryDao with the same rules as its SQL, so the real repository runs in unit tests. */
class FakeHistoryDao(private val videos: FakeVideoDao) : HistoryDao {
    val rows = MutableStateFlow<Map<Pair<Long, String>, HistoryEntity>>(emptyMap())

    private fun of(personaId: Long) = rows.map { m -> m.values.filter { it.personaId == personaId } }

    override fun observe(personaId: Long): Flow<List<HistoryRow>> = combine(of(personaId), videos.rows) { h, v ->
        h.sortedByDescending { it.lastWatchedAt }.mapNotNull { e ->
            v[e.videoId]?.let {
                HistoryRow(it, e.lastWatchedAt, e.positionSec, e.durationSec, e.isWatched, e.watchedAt, e.completedAt)
            }
        }
    }

    override fun observeEntries(personaId: Long): Flow<List<HistoryEntity>> = of(personaId)

    override fun observeWatchedIds(personaId: Long): Flow<List<String>> =
        of(personaId).map { h -> h.filter { it.isWatched }.map { it.videoId } }

    override fun observeCompletedIds(personaId: Long): Flow<List<String>> =
        of(personaId).map { h -> h.filter { it.completedAt != null }.map { it.videoId } }

    override fun observeHiddenIds(personaId: Long): Flow<List<String>> =
        of(personaId).map { h -> h.filter { it.isWatched || it.completedAt != null }.map { it.videoId } }

    override suspend fun get(personaId: Long, videoId: String): HistoryEntity? = rows.value[personaId to videoId]

    override suspend fun upsert(entry: HistoryEntity) = rows.update {
        it + ((entry.personaId to entry.videoId) to entry)
    }

    override suspend fun setCompletedAt(personaId: Long, videoId: String, at: Long?) = rows.update { m ->
        val e = m[personaId to videoId] ?: return@update m
        m + ((personaId to videoId) to e.copy(completedAt = at))
    }

    override suspend fun delete(personaId: Long, videoId: String) = rows.update { it - (personaId to videoId) }

    override suspend fun clear(personaId: Long) = rows.update { m -> m.filterKeys { it.first != personaId } }
}
