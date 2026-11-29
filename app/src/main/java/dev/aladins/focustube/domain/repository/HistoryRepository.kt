package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.domain.model.HistoryEntry
import dev.aladins.focustube.domain.model.WatchProgress
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/** A persona's History: one entry per video, with progress and whether it was watched. */
interface HistoryRepository {
    /** Newest first. */
    fun observe(personaId: Long): Flow<List<HistoryEntry>>

    /** Progress of every video this persona has started, by video id (progress bars). */
    fun observeProgress(personaId: Long): Flow<Map<String, WatchProgress>>

    /** Ids of watched videos. */
    fun observeWatchedIds(personaId: Long): Flow<Set<String>>

    /** Ids of videos the persona marked complete. */
    fun observeCompletedIds(personaId: Long): Flow<Set<String>>

    /**
     * Ids the persona's feeds leave out: watched or completed. Used by the Channels feed, and by
     * picks and AI search (Milestones 6 and 7).
     */
    fun observeHiddenIds(personaId: Long): Flow<Set<String>>

    suspend fun getProgress(personaId: Long, videoId: String): WatchProgress?

    /** Saves progress at [at]. Watched never goes back to unwatched; a completed mark is kept. */
    suspend fun save(personaId: Long, videoId: String, progress: WatchProgress, at: Instant)

    /**
     * Marks a video complete at [at]. A video never played gets a History entry at position 0
     * ([durationSeconds] long). Watched state and position are not touched.
     */
    suspend fun markComplete(personaId: Long, videoId: String, durationSeconds: Long, at: Instant)

    /**
     * Removes the completed mark. An entry that exists only because of it (never played: not
     * watched, position 0) is removed from History. A watched video stays watched.
     */
    suspend fun undoComplete(personaId: Long, videoId: String)

    /** Removes the entry, and with it any completed mark. */
    suspend fun remove(personaId: Long, videoId: String)

    /** Puts a removed entry back exactly as it was, completed mark included (Undo). */
    suspend fun restore(personaId: Long, entry: HistoryEntry)

    /** Removes the persona's whole History and completed marks (asked to confirm first; no Undo). */
    suspend fun clear(personaId: Long)
}
