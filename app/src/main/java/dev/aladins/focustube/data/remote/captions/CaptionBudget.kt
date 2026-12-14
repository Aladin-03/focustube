package dev.aladins.focustube.data.remote.captions

import dev.aladins.focustube.domain.model.BlockedReason
import dev.aladins.focustube.domain.model.CaptionResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * How many caption downloads YouTube allows us (ARCHITECTURE "YouTube's download limit"; decided 14
 * Dec 2026): in memory, app-wide; the block itself is saved in [store] ([restore] before a build's
 * first take, [save] after its downloads), so a restart inside a block downloads nothing.
 * - each build gets at most its own share ([startBuild], never more than [PER_BUILD]);
 * - at most [PER_WINDOW] downloads start in any [WINDOW] across the app;
 * - when blocked (a whole-route block: 429, reCAPTCHA, the "not a bot" check; or [BLOCKED_IN_A_ROW]
 *   `Blocked` answers in a row) nothing is downloaded until [probeAfter] after the last failure;
 *   then one download is let through as a probe, and its success turns captions back on.
 *
 * Saved captions never ask the budget. "2 at a time" is the repository's semaphore.
 */
@Singleton
class CaptionBudget @Inject constructor(
    private val clock: Clock,
    private val debug: CaptionDebugSwitch,
    private val store: CaptionBlockStore
) {
    private val started = ArrayDeque<Instant>()
    private var lastFailure: Instant? = null
    private var blockedSince: Instant? = null
    private var lastProbe: Instant? = null
    private var restored = false
    private var probing = false
    private var blockedInARow = 0

    /** One build's share of downloads. */
    class Build internal constructor(val max: Int) {
        internal var taken = 0
    }

    /** What [take] allows. */
    enum class Take(val allowed: Boolean) {
        Download(true),

        /** Captions are blocked; this one download checks whether they work again. */
        Probe(true),

        /** The build used its share. */
        BuildUsedUp(false),

        /** [PER_WINDOW] downloads already started in the last [WINDOW]. */
        WindowFull(false),

        /** Blocked, and not time to probe yet (or a probe is running). */
        Blocked(false)
    }

    /** Starts a build that may download up to [wanted] captions (at most [PER_BUILD]). */
    fun startBuild(wanted: Int): Build = Build(wanted.coerceIn(0, PER_BUILD))

    /** True while captions are blocked (until a probe succeeds). */
    @get:Synchronized
    val isBlocked: Boolean get() = lastFailure != null

    /** Asks for one download for [build]; an allowed take must be followed by [record]. */
    @Synchronized
    fun take(build: Build): Take {
        if (build.taken >= build.max) return Take.BuildUsedUp
        val now = clock.now()
        while (started.isNotEmpty() && started.first() <= now - WINDOW) started.removeFirst()
        val failure = lastFailure
        val take =
            when {
                failure != null && (probing || now < failure + probeAfter) -> return Take.Blocked
                failure != null -> Take.Probe.also { probing = true }
                started.size >= PER_WINDOW -> return Take.WindowFull
                else -> Take.Download
            }
        build.taken++
        started.addLast(now)
        return take
    }

    /** Counts the [result] of an allowed [take]. */
    @Synchronized
    fun record(take: Take, result: CaptionResult) {
        if (take == Take.Probe) probing = false
        when (result) {
            is CaptionResult.Found, CaptionResult.None -> {
                blockedInARow = 0
                lastFailure = null
                blockedSince = null
                lastProbe = null
            }

            CaptionResult.Network -> Unit

            is CaptionResult.Blocked -> {
                blockedInARow++
                if (take == Take.Probe || result.reason.wholeRoute || blockedInARow >= BLOCKED_IN_A_ROW) {
                    val now = clock.now()
                    if (blockedSince == null) blockedSince = now
                    if (take == Take.Probe) lastProbe = now
                    lastFailure = now
                    blockedInARow = 0
                }
            }
        }
    }

    /**
     * Once per app run, before the first take: takes up a block saved by an earlier run (blocked
     * until 30 minutes after its last failure, as if the app had never stopped).
     */
    suspend fun restore() {
        if (synchronized(this) { restored }) return
        val block = store.load()
        synchronized(this) {
            if (restored) return
            restored = true
            if (block != null && lastFailure == null) {
                blockedSince = block.since
                lastProbe = block.lastProbe
                lastFailure = block.lastProbe ?: block.since
            }
        }
    }

    /** Saves the block as it is now (or clears it), so the next app run knows. */
    suspend fun save() {
        val block = synchronized(this) { blockedSince?.let { CaptionBlockStore.Block(it, lastProbe) } }
        store.save(block)
    }

    /** Debug builds: acts as if YouTube had just blocked captions (to test the probe). */
    @Synchronized
    fun markBlocked() = record(Take.Download, CaptionResult.Blocked(BlockedReason.RateLimited))

    private val probeAfter: Duration get() = debug.probeAfter ?: PROBE_AFTER

    companion object {
        /** Downloads per build at most (For you Refresh, Show more, AI search). */
        const val PER_BUILD = 20

        /** Downloads at most in any [WINDOW], across the app. */
        const val PER_WINDOW = 25
        val WINDOW = 10.minutes

        /** After a block, the next build probes once this long after the last failure. */
        val PROBE_AFTER = 30.minutes

        /** `Blocked` answers in a row that count as a block. */
        const val BLOCKED_IN_A_ROW = 3
    }
}
