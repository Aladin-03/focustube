package dev.aladins.focustube

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.runner.Description
import org.junit.runner.Result
import org.junit.runner.notification.RunListener

/**
 * Deletes the preferences files Hilt tests create in the app's cache (`test-prefs-*.preferences_pb`,
 * see `TestSettingsModule`): once when a run starts (left over from an earlier run that stopped)
 * and after every test. Touches nothing else: the app's own files and saved key stay.
 */
class TestPrefsCleaner : RunListener() {
    override fun testRunStarted(description: Description?) = clean()

    override fun testFinished(description: Description?) = clean()

    override fun testRunFinished(result: Result?) = clean()

    private fun clean() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        cache.listFiles { file -> file.isFile && file.name.startsWith(PREFIX) && file.name.contains(SUFFIX) }
            ?.forEach { it.delete() }
    }

    private companion object {
        const val PREFIX = "test-prefs-"

        /** Also matches DataStore's ".preferences_pb.tmp" while it writes. */
        const val SUFFIX = ".preferences_pb"
    }
}
