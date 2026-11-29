package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.domain.model.HiddenChannel
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * "Never show [channel]" per persona: kept out of For you, roadmaps and AI search, but not out of
 * My channels or Classic search.
 */
interface HiddenChannelRepository {
    /** The persona's hidden channels, most recently hidden first (edit persona screen). */
    fun observe(personaId: Long): Flow<List<HiddenChannel>>

    fun observeIds(personaId: Long): Flow<Set<String>>

    suspend fun hide(personaId: Long, channelId: String)

    suspend fun unhide(personaId: Long, channelId: String)

    /** Undo of Unhide: hides it again with its original date. */
    suspend fun restore(personaId: Long, channelId: String, hiddenAt: Instant)
}
