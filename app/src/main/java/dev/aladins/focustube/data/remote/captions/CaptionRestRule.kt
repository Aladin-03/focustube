package dev.aladins.focustube.data.remote.captions

import dev.aladins.focustube.domain.model.BlockedReason
import dev.aladins.focustube.domain.model.CaptionResult
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * When the caption reader rests (ARCHITECTURE "Errors"; decided 14 Dec 2026): for [REST] after a
 * sign that the whole route is blocked (429, reCAPTCHA, the "not a bot" check) or after
 * [BLOCKED_IN_A_ROW] `Blocked` answers in a row, so a broken route doesn't slow every Refresh. A
 * PO-token track alone only blocks its video. In memory: a new app run tries again.
 */
class CaptionRestRule(private val clock: Clock) {
    private var restUntil: Instant? = null
    private var blockedInARow = 0

    @Synchronized
    fun isResting(): Boolean = restUntil?.let { clock.now() < it } == true

    /** Counts a read's [result]; true when it starts a rest. */
    @Synchronized
    fun record(result: CaptionResult): Boolean {
        when (result) {
            is CaptionResult.Found, CaptionResult.None -> blockedInARow = 0

            CaptionResult.Network -> Unit

            is CaptionResult.Blocked -> {
                if (result.reason == BlockedReason.Resting || result.reason == BlockedReason.ForcedOff) return false
                blockedInARow++
                if (result.reason.wholeRoute || blockedInARow >= BLOCKED_IN_A_ROW) {
                    restUntil = clock.now() + REST
                    blockedInARow = 0
                    return true
                }
            }
        }
        return false
    }

    companion object {
        val REST = 1.hours
        const val BLOCKED_IN_A_ROW = 3
    }
}
