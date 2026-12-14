package dev.aladins.focustube.data.remote.captions

import dev.aladins.focustube.data.remote.captions.CaptionBudget.Take
import dev.aladins.focustube.domain.model.BlockedReason
import dev.aladins.focustube.domain.model.CaptionResult
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.VideoCaptions
import dev.aladins.focustube.testing.FakeCaptionBlockStore
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The per-build share, the 10-minute window, blocks and the 30-minute probe. (2 at a time and saved captions: DefaultCaptionRepositoryTest.) */
class CaptionBudgetTest {
    private var now = Instant.fromEpochMilliseconds(10.days.inWholeMilliseconds)
    private val clock = object : Clock {
        override fun now() = now
    }
    private val debug = CaptionDebugSwitch()
    private val store = FakeCaptionBlockStore()
    private val budget = CaptionBudget(clock, debug, store)
    private val found = CaptionResult.Found(VideoCaptions("v", CaptionSource.Auto, "en", "en", "text"))
    private val rateLimited = CaptionResult.Blocked(BlockedReason.RateLimited)

    private fun CaptionBudget.download(build: CaptionBudget.Build, result: CaptionResult = found): Take =
        take(build).also { if (it.allowed) record(it, result) }

    @Test
    fun aBuildGetsItsShare_andNeverMoreThan20() {
        val build = budget.startBuild(15)
        repeat(15) { assertEquals(Take.Download, budget.download(build)) }
        assertEquals(Take.BuildUsedUp, budget.take(build))
        assertEquals(20, budget.startBuild(99).max)
    }

    @Test
    fun atMost25DownloadsInAny10Minutes_acrossBuilds() {
        repeat(2) {
            val build = budget.startBuild(12)
            repeat(12) { budget.download(build) }
        }
        val third = budget.startBuild(12)
        assertEquals(Take.Download, budget.download(third))
        assertEquals(Take.WindowFull, budget.take(third))

        // The first downloads leave the window 10 minutes after they started.
        now += 10.minutes
        assertEquals(Take.Download, budget.download(third))
    }

    @Test
    fun aWholeRouteBlock_pausesEveryBuild_thenOneProbeAfter30Minutes_turnsCaptionsBackOn() {
        budget.download(budget.startBuild(5), rateLimited)
        assertTrue(budget.isBlocked)

        now += 29.minutes
        assertEquals(Take.Blocked, budget.take(budget.startBuild(5)))

        now += 1.minutes
        val build = budget.startBuild(5)
        val probe = budget.take(build)
        assertEquals(Take.Probe, probe)
        // Only one probe at a time.
        assertEquals(Take.Blocked, budget.take(build))
        budget.record(probe, found)

        assertFalse(budget.isBlocked)
        assertEquals(Take.Download, budget.take(build))
    }

    @Test
    fun aFailedProbe_waitsAnother30Minutes() {
        budget.download(budget.startBuild(1), rateLimited)
        now += 30.minutes
        assertEquals(Take.Probe, budget.download(budget.startBuild(1), CaptionResult.Blocked(BlockedReason.EmptyBody)))

        assertTrue(budget.isBlocked)
        now += 29.minutes
        assertEquals(Take.Blocked, budget.take(budget.startBuild(1)))
        now += 1.minutes
        assertEquals(Take.Probe, budget.take(budget.startBuild(1)))
    }

    @Test
    fun threeBlockedInARow_areABlock_butOneVideosPoTokenIsNot() {
        val build = budget.startBuild(10)
        val poToken = CaptionResult.Blocked(BlockedReason.PoToken)
        budget.download(build, poToken)
        budget.download(build, found)
        budget.download(build, poToken)
        budget.download(build, poToken)
        assertFalse(budget.isBlocked)
        budget.download(build, poToken)
        assertTrue(budget.isBlocked)
    }

    @Test
    fun aShorterDebugWait_probesSooner_andMarkBlockedSimulatesABlock() {
        debug.probeAfter = 60.seconds
        budget.markBlocked()
        assertTrue(budget.isBlocked)
        now += 61.seconds
        assertEquals(Take.Probe, budget.take(budget.startBuild(1)))
    }

    @Test
    fun theBlockIsSaved_aRestartInsideThe30MinutesDownloadsNothing_thenProbes() = runTest {
        val build = budget.startBuild(5)
        budget.download(build, rateLimited)
        budget.save()
        val since = now
        assertEquals(CaptionBlockStore.Block(since, lastProbe = null), store.saved)

        // The app restarts 10 minutes later: a new budget takes up the saved block.
        now += 10.minutes
        val restarted = CaptionBudget(clock, CaptionDebugSwitch(), store)
        restarted.restore()
        assertTrue(restarted.isBlocked)
        assertEquals(Take.Blocked, restarted.take(restarted.startBuild(5)))

        // 30 minutes after the failure: one probe; a failed probe is saved as the last probe.
        now += 20.minutes
        val probe = restarted.startBuild(5)
        assertEquals(Take.Probe, restarted.take(probe))
        restarted.record(Take.Probe, rateLimited)
        restarted.save()
        assertEquals(CaptionBlockStore.Block(since, lastProbe = now), store.saved)

        // The next probe 30 minutes later works: the saved block is cleared.
        now += 30.minutes
        val again = restarted.startBuild(1)
        assertEquals(Take.Probe, restarted.take(again))
        restarted.record(Take.Probe, found)
        restarted.save()
        assertFalse(restarted.isBlocked)
        assertNull(store.saved)
    }
}
