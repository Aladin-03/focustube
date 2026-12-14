package dev.aladins.focustube

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import dev.aladins.focustube.debug.KeepInFrontActivity
import org.junit.runner.Description
import org.junit.runner.notification.RunListener

/**
 * Opens [KeepInFrontActivity] before every test unless one is already open, so the app always has
 * a screen in front. Some phones (Transsion's Usf_Hiber) freeze an app a few seconds after its last
 * screen closes, which froze the tests that show no screen. The test framework closes leftover
 * screens at the start of a run, so opening it once is not enough. A test's own screen opens on
 * top of it (rules run after this), and the blank screen comes back to the front when it closes.
 */
class KeepInFrontListener : RunListener() {
    override fun testStarted(description: Description?) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (isOpen()) return
        instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, KeepInFrontActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** True when a [KeepInFrontActivity] exists in any stage before destroyed. */
    private fun isOpen(): Boolean {
        var open = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            open = LIVE.any { stage -> monitor.getActivitiesInStage(stage).any { it is KeepInFrontActivity } }
        }
        return open
    }

    private companion object {
        val LIVE = listOf(Stage.PRE_ON_CREATE, Stage.CREATED, Stage.STARTED, Stage.RESUMED, Stage.PAUSED, Stage.STOPPED)
    }
}
