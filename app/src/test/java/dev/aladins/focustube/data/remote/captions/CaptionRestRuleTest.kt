package dev.aladins.focustube.data.remote.captions

import dev.aladins.focustube.domain.model.BlockedReason
import dev.aladins.focustube.domain.model.CaptionResult
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reader rests 1 hour only when the whole route looks blocked (decided 14 Dec 2026). */
class CaptionRestRuleTest {
    private var now = Instant.fromEpochMilliseconds(1_000_000)
    private val rule = CaptionRestRule(
        object : Clock {
            override fun now() = now
        }
    )

    private fun blocked(reason: BlockedReason) = CaptionResult.Blocked(reason)

    @Test
    fun wholeRouteSigns_restAtOnce_forOneHour() {
        for (reason in listOf(BlockedReason.RateLimited, BlockedReason.Recaptcha, BlockedReason.BotCheck)) {
            now += CaptionRestRule.REST * 2
            assertFalse(rule.isResting())
            assertTrue(rule.record(blocked(reason)))
            assertTrue(rule.isResting())
            now += 59.minutes
            assertTrue(rule.isResting())
            now += 1.minutes
            assertFalse(rule.isResting())
        }
    }

    @Test
    fun onePoTokenVideo_doesNotRest_threeBlockedInARowDo() {
        assertFalse(rule.record(blocked(BlockedReason.PoToken)))
        assertFalse(rule.record(blocked(BlockedReason.EmptyBody)))
        assertFalse(rule.isResting())
        assertTrue(rule.record(blocked(BlockedReason.PoToken)))
        assertTrue(rule.isResting())
    }

    @Test
    fun aReadOrNoTracks_resetsTheCount_networkAndRestingDont() {
        rule.record(blocked(BlockedReason.PoToken))
        rule.record(blocked(BlockedReason.PoToken))
        rule.record(CaptionResult.None)
        rule.record(blocked(BlockedReason.PoToken))
        rule.record(CaptionResult.Network)
        rule.record(blocked(BlockedReason.Resting))
        rule.record(blocked(BlockedReason.ForcedOff))
        assertFalse(rule.record(blocked(BlockedReason.PoToken)))
        assertFalse(rule.isResting())
    }
}
