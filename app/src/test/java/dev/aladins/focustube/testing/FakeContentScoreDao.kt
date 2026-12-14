package dev.aladins.focustube.testing

import dev.aladins.focustube.data.local.dao.ContentScoreDao
import dev.aladins.focustube.data.local.entity.ContentScoreEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** In-memory [ContentScoreDao]. */
class FakeContentScoreDao : ContentScoreDao {
    val rows = MutableStateFlow<List<ContentScoreEntity>>(emptyList())

    override suspend fun forContext(personaId: Long, contextHash: String): List<ContentScoreEntity> =
        rows.value.filter { it.personaId == personaId && it.contextHash == contextHash }

    override suspend fun upsert(rows: List<ContentScoreEntity>) = this.rows.update { list ->
        val keys = rows.map { Triple(it.personaId, it.videoId, it.contextHash) }.toSet()
        list.filterNot { Triple(it.personaId, it.videoId, it.contextHash) in keys } + rows
    }

    override suspend fun deleteOlderThan(cutoff: Long): Int {
        val old = rows.value.count { it.scoredAt < cutoff }
        rows.update { list -> list.filterNot { it.scoredAt < cutoff } }
        return old
    }

    override suspend fun deleteForPersona(personaId: Long) = rows.update { list ->
        list.filterNot {
            it.personaId ==
                personaId
        }
    }
}
