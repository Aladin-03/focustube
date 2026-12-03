package dev.aladins.focustube.testing

import dev.aladins.focustube.data.local.dao.WatchLaterDao
import dev.aladins.focustube.data.local.entity.WatchLaterEntity
import dev.aladins.focustube.data.local.entity.WatchLaterRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory [WatchLaterDao] (rows only; the joined [observe] isn't needed by its users). */
class FakeWatchLaterDao : WatchLaterDao {
    val rows = MutableStateFlow<List<WatchLaterEntity>>(emptyList())

    override fun observe(personaId: Long): Flow<List<WatchLaterRow>> = error("not used")

    override fun observeIds(personaId: Long): Flow<List<String>> =
        rows.map { list -> list.filter { it.personaId == personaId }.map { it.videoId } }

    override suspend fun insert(item: WatchLaterEntity) {
        if (rows.value.none { it.personaId == item.personaId && it.videoId == item.videoId }) rows.update { it + item }
    }

    override suspend fun upsert(item: WatchLaterEntity) = rows.update { list ->
        list.filterNot { it.personaId == item.personaId && it.videoId == item.videoId } + item
    }

    override suspend fun delete(personaId: Long, videoId: String) =
        rows.update { list -> list.filterNot { it.personaId == personaId && it.videoId == videoId } }

    override suspend fun deleteForPersona(personaId: Long) = rows.update { list ->
        list.filterNot {
            it.personaId ==
                personaId
        }
    }
}
