package dev.aladins.focustube.data.remote.openai

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Debug builds only set this (through DebugCaptionsReceiver): while [forceFail] is on, content
 * judging fails at once (no OpenAI call), to test the "Ranked by title" fallback. In memory; always
 * off in a release build.
 */
@Singleton
class JudgeDebugSwitch @Inject constructor() {
    @Volatile
    var forceFail: Boolean = false
}
