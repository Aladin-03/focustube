package dev.aladins.focustube.testing

import dev.aladins.focustube.data.local.dao.CaptionDao
import dev.aladins.focustube.data.local.entity.VideoCaptionEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** In-memory [CaptionDao]. */
class FakeCaptionDao : CaptionDao {
    val rows = MutableStateFlow<Map<String, VideoCaptionEntity>>(emptyMap())

    override suspend fun get(videoId: String): VideoCaptionEntity? = rows.value[videoId]

    override suspend fun upsert(row: VideoCaptionEntity) = rows.update { it + (row.videoId to row) }

    override suspend fun deleteOlderThan(cutoff: Long): Int {
        val old = rows.value.values.filter { it.fetchedAt < cutoff }.map { it.videoId }.toSet()
        rows.update { it - old }
        return old.size
    }
}
