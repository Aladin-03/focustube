package dev.aladins.focustube.data.repository

import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.testing.DirectTransactionRunner
import dev.aladins.focustube.testing.FakeHistoryDao
import dev.aladins.focustube.testing.FakeVideoDao
import dev.aladins.focustube.testing.videoEntity
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mark complete rules of the real History repository (REQUIREMENTS.md, Library). */
class DefaultHistoryRepositoryTest {
    private val videos = FakeVideoDao()
    private val dao = FakeHistoryDao(videos)
    private val repo = DefaultHistoryRepository(dao, DirectTransactionRunner)
    private val at = Instant.fromEpochMilliseconds(1_000)
    private val later = Instant.fromEpochMilliseconds(2_000)

    private suspend fun seed(vararg ids: String) = videos.upsertAll(ids.map { videoEntity(it) })

    @Test
    fun completingANeverPlayedVideoAddsItToHistoryAtZero_andHidesIt() = runTest {
        seed("a")
        repo.markComplete(1, "a", 664, at)
        val entry = repo.observe(1).first().single()
        assertEquals(at, entry.completedAt)
        assertEquals(0L, entry.progress.positionSeconds)
        assertFalse(entry.progress.isWatched)
        assertEquals(setOf("a"), repo.observeHiddenIds(1).first())
        assertEquals(setOf("a"), repo.observeCompletedIds(1).first())
        assertEquals(emptySet<String>(), repo.observeHiddenIds(2).first()) // per persona
    }

    @Test
    fun undoOnANeverPlayedVideoRemovesItFromHistory() = runTest {
        seed("a")
        repo.markComplete(1, "a", 664, at)
        repo.undoComplete(1, "a")
        assertTrue(repo.observe(1).first().isEmpty())
        assertEquals(emptySet<String>(), repo.observeHiddenIds(1).first())
    }

    @Test
    fun undoNeverUnwatches_andAStartedVideoKeepsItsPosition() = runTest {
        seed("w", "s")
        repo.save(1, "w", WatchProgress(400, 664, true), at)
        repo.save(1, "s", WatchProgress(120, 664, false), at)
        repo.markComplete(1, "w", 664, later)
        repo.markComplete(1, "s", 664, later)
        repo.undoComplete(1, "w")
        repo.undoComplete(1, "s")

        val w = repo.getProgress(1, "w")!!
        assertTrue(w.isWatched)
        assertEquals(400L, w.positionSeconds)
        assertEquals(120L, repo.getProgress(1, "s")!!.positionSeconds)
        assertEquals(setOf("w"), repo.observeHiddenIds(1).first()) // watched still hidden
        assertEquals(emptySet<String>(), repo.observeCompletedIds(1).first())
    }

    @Test
    fun progressSavesKeepTheCompletedMark() = runTest {
        seed("a")
        repo.markComplete(1, "a", 664, at)
        repo.save(1, "a", WatchProgress(30, 664, false), later)
        assertNotNull(repo.observe(1).first().single().completedAt)
    }

    @Test
    fun removingTheHistoryRowRemovesTheMark_andRestoreBringsItBack() = runTest {
        seed("a", "b")
        repo.save(1, "a", WatchProgress(400, 664, true), at)
        repo.markComplete(1, "a", 664, later)
        val entry = repo.observe(1).first().single { it.video.id == "a" }

        repo.remove(1, "a")
        assertEquals(emptySet<String>(), repo.observeHiddenIds(1).first())
        repo.restore(1, entry)
        val back = repo.observe(1).first().single()
        assertEquals(later, back.completedAt)
        assertEquals(at, back.watchedAt)

        repo.markComplete(1, "b", 100, later)
        repo.clear(1)
        assertEquals(emptySet<String>(), repo.observeHiddenIds(1).first())
    }

    @Test
    fun completingAgainDoesNotCreateASecondEntry() = runTest {
        seed("a")
        repo.markComplete(1, "a", 664, at)
        repo.markComplete(1, "a", 664, later)
        assertEquals(1, repo.observe(1).first().size)
        assertNull(repo.getProgress(2, "a"))
    }
}
