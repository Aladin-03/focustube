package dev.aladins.focustube.data.remote.captions

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration

/**
 * Debug builds only set this (through DebugCaptionsReceiver); always off in a release build. In
 * memory.
 * - [forceFail]: every build reads no captions (not even saved ones) and judges from descriptions,
 *   as when YouTube blocks them.
 * - [probeAfter]: a shorter wait than 30 minutes before a block is probed, to test the probe.
 */
@Singleton
class CaptionDebugSwitch @Inject constructor() {
    @Volatile
    var forceFail: Boolean = false

    @Volatile
    var probeAfter: Duration? = null
}
