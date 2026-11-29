package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.HiddenSet
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.PickBatch
import dev.aladins.focustube.testing.video
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Paging through a saved batch: fixed pages, drop-outs, Show more and the end of the batch. */
class BuildPicksListUseCaseTest {
    private val build = BuildPicksListUseCase()
    private val batch = PickBatch(
        id = 1,
        personaId = 1,
        createdAt = Instant.fromEpochMilliseconds(0),
        regions = emptyList(),
        goalHash = "g",
        phrases = emptyList(),
        picks = (0 until 30).map { i ->
            Pick(video("v$i").copy(channelId = "ch$i"), i, page = i / 12, "r", null, false)
        }
    )

    private fun ids(list: List<Pick>) = list.map { it.video.id }

    @Test
    fun showsThePagesReached_thenTheEnd() {
        val first = build(batch, HiddenSet(), pagesShown = 1)
        assertEquals((0 until 12).map { "v$it" }, ids(first.picks))
        assertTrue(first.hasMore)
        assertEquals(24, build(batch, HiddenSet(), 2).picks.size)
        val all = build(batch, HiddenSet(), 3)
        assertEquals(30, all.picks.size)
        assertFalse(all.hasMore)
        assertTrue(all.isBatchUsedUp)
    }

    @Test
    fun dropOutsLeaveAGap_laterPicksDontMoveUp_andUndoPutsItBack() {
        val hidden = HiddenSet(thumbsDown = setOf("v3"), watchedOrCompleted = setOf("v5"), channelIds = setOf("ch7"))
        val list = build(batch, hidden, 1)
        assertEquals(9, list.picks.size)
        assertFalse("v12" in ids(list.picks))
        assertEquals((0 until 12).map { "v$it" }, ids(build(batch, HiddenSet(), 1).picks)) // Undo: same place
    }

    @Test
    fun showMoreSkipsAPageWhosePicksAreAllHidden() {
        val hidden = HiddenSet(thumbsDown = (12 until 24).map { "v$it" }.toSet())
        assertEquals(3, build.nextPagesShown(batch, hidden, pagesShown = 1))
        assertTrue(build(batch, hidden, 1).hasMore)
        val gone = HiddenSet(thumbsDown = (12 until 30).map { "v$it" }.toSet())
        assertTrue(build(batch, gone, 1).isBatchUsedUp)
        assertEquals(1, build.nextPagesShown(batch, gone, 1))
    }
}
