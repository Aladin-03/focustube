package dev.aladins.focustube.testing

import dev.aladins.focustube.domain.model.HistoryEntry
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.model.WatchLaterItem
import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.domain.repository.HistoryRepository
import dev.aladins.focustube.domain.repository.WatchLaterRepository
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory Watch later per persona; [videos] supplies details for ids. */
class FakeWatchLaterRepository(private val videos: Map<String, Video> = emptyMap()) : WatchLaterRepository {
    /** (personaId, videoId) -> addedAt millis. */
    val rows = MutableStateFlow<Map<Pair<Long, String>, Long>>(emptyMap())
    private var clock = 1_000L

    override fun observe(personaId: Long): Flow<List<WatchLaterItem>> = rows.map { m ->
        m.filterKeys { it.first == personaId }.entries.sortedByDescending { it.value }.map { (k, at) ->
            WatchLaterItem(videos[k.second] ?: video(k.second), Instant.fromEpochMilliseconds(at), null)
        }
    }

    override fun observeIds(personaId: Long): Flow<Set<String>> = rows.map { m ->
        m.keys.filter { it.first == personaId }.map { it.second }.toSet()
    }

    override suspend fun add(personaId: Long, videoId: String) =
        rows.update { if ((personaId to videoId) in it) it else it + ((personaId to videoId) to clock++) }

    override suspend fun remove(personaId: Long, videoId: String) = rows.update { it - (personaId to videoId) }

    override suspend fun restore(personaId: Long, item: WatchLaterItem) =
        rows.update { it + ((personaId to item.video.id) to item.addedAt.toEpochMilliseconds()) }
}

/**
 * In-memory History per persona, with the same rules as the real one: watched is sticky, a
 * completed mark survives progress saves, and undoing a completion removes an entry that exists
 * only because of it.
 */
class FakeHistoryRepository(private val videos: Map<String, Video> = emptyMap()) : HistoryRepository {
    val rows = MutableStateFlow<Map<Pair<Long, String>, Pair<WatchProgress, Instant>>>(emptyMap())

    /** (personaId, videoId) -> when it was marked complete. */
    val completed = MutableStateFlow<Map<Pair<Long, String>, Instant>>(emptyMap())
    var saveCount = 0
        private set

    override fun observe(personaId: Long): Flow<List<HistoryEntry>> = combine(rows, completed) { m, c ->
        m.filterKeys { it.first == personaId }.entries.sortedByDescending { it.value.second }.map { (k, v) ->
            HistoryEntry(videos[k.second] ?: video(k.second), v.second, v.first, completedAt = c[k])
        }
    }

    override fun observeProgress(personaId: Long): Flow<Map<String, WatchProgress>> = rows.map { m ->
        m.filterKeys { it.first == personaId }.map { (k, v) -> k.second to v.first }.toMap()
    }

    override fun observeWatchedIds(personaId: Long): Flow<Set<String>> = rows.map { m ->
        m.filter { it.key.first == personaId && it.value.first.isWatched }.map { it.key.second }.toSet()
    }

    override fun observeCompletedIds(personaId: Long): Flow<Set<String>> = completed.map { c ->
        c.keys.filter { it.first == personaId }.map { it.second }.toSet()
    }

    override fun observeHiddenIds(personaId: Long): Flow<Set<String>> =
        combine(observeWatchedIds(personaId), observeCompletedIds(personaId)) { w, c -> w + c }

    override suspend fun getProgress(personaId: Long, videoId: String): WatchProgress? =
        rows.value[personaId to videoId]?.first

    override suspend fun save(personaId: Long, videoId: String, progress: WatchProgress, at: Instant) {
        saveCount++
        val wasWatched = rows.value[personaId to videoId]?.first?.isWatched == true
        rows.update {
            it + ((personaId to videoId) to (progress.copy(isWatched = wasWatched || progress.isWatched) to at))
        }
    }

    override suspend fun markComplete(personaId: Long, videoId: String, durationSeconds: Long, at: Instant) {
        val key = personaId to videoId
        if (key !in rows.value) rows.update { it + (key to (WatchProgress(0, durationSeconds, false) to at)) }
        completed.update { it + (key to at) }
    }

    override suspend fun undoComplete(personaId: Long, videoId: String) {
        val key = personaId to videoId
        completed.update { it - key }
        val progress = rows.value[key]?.first ?: return
        if (!progress.isWatched && progress.positionSeconds == 0L) rows.update { it - key }
    }

    override suspend fun remove(personaId: Long, videoId: String) {
        rows.update { it - (personaId to videoId) }
        completed.update { it - (personaId to videoId) }
    }

    override suspend fun restore(personaId: Long, entry: HistoryEntry) {
        rows.update { it + ((personaId to entry.video.id) to (entry.progress to entry.lastWatchedAt)) }
        entry.completedAt?.let { at -> completed.update { it + ((personaId to entry.video.id) to at) } }
    }

    override suspend fun clear(personaId: Long) {
        rows.update { m -> m.filterKeys { it.first != personaId } }
        completed.update { m -> m.filterKeys { it.first != personaId } }
    }
}
