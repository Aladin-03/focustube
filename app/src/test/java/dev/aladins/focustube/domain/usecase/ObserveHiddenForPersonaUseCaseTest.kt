package dev.aladins.focustube.domain.usecase

import app.cash.turbine.test
import dev.aladins.focustube.domain.model.HiddenSet
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.testing.PicksTestRig
import dev.aladins.focustube.testing.video
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The hidden set changes the moment any of its parts does; thumbs toggle and undo. */
class ObserveHiddenForPersonaUseCaseTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun reactsAtOnceToEachPart_perPersona() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val v = video("v1").copy(channelId = "UC_a")
        rig.observeHidden(1).test {
            assertEquals(HiddenSet(), awaitItem())
            rig.history.save(1, "w", WatchProgress(400, 664, true), Instant.fromEpochMilliseconds(0))
            assertEquals(setOf("w"), awaitItem().watchedOrCompleted)
            rig.history.markComplete(1, "c", 664, Instant.fromEpochMilliseconds(0))
            assertEquals(setOf("w", "c"), awaitItem().watchedOrCompleted)
            rig.setThumb(1, v, Thumb.Down)
            assertEquals(setOf("v1"), awaitItem().thumbsDown)
            rig.hiddenChannels.hide(1, "UC_b")
            assertEquals(setOf("UC_b"), awaitItem().channelIds)
            rig.setThumb(2, v, Thumb.Down) // another persona: no change here
            expectNoEvents()
        }
    }

    @Test
    fun thumbsToggle_theOtherThumbReplaces_andUndoRestoresWhatWasThere() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val v = video("v1")
        assertEquals(null, rig.setThumb(1, v, Thumb.Up))
        assertEquals(Thumb.Up, rig.feedback.get(1, "v1"))
        assertEquals(Thumb.Up, rig.setThumb(1, v, Thumb.Down)) // replaces
        assertEquals(Thumb.Down, rig.feedback.get(1, "v1"))
        rig.setThumb.undo(1, v, before = Thumb.Up)
        assertEquals(Thumb.Up, rig.feedback.get(1, "v1"))
        rig.setThumb(1, v, Thumb.Up) // tap again: taken back
        assertEquals(null, rig.feedback.get(1, "v1"))
    }
}
