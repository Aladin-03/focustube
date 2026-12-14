package dev.aladins.focustube.data.remote.captions

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Debug builds only set this (through DebugCaptionsReceiver): while [forceFail] is on, every caption
 * read gives `Blocked(ForcedOff)` without a request, to test the "Ranked by title" fallback. In
 * memory; always off in a release build.
 */
@Singleton
class CaptionDebugSwitch @Inject constructor() {
    @Volatile
    var forceFail: Boolean = false
}
