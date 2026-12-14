package dev.aladins.focustube

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

/**
 * Runs instrumented tests in Hilt's test application so tests can swap modules; cleans test
 * preferences. [KeepInFrontListener] keeps a blank screen open for every test, so phones that
 * freeze an app without a screen in front (Transsion's Usf_Hiber) don't freeze the tests.
 */
class HiltTestRunner : AndroidJUnitRunner() {
    /** Adds [TestPrefsCleaner] and [KeepInFrontListener] to any listeners passed with `-e listener`. */
    override fun onCreate(arguments: Bundle) {
        val listeners =
            listOfNotNull(
                arguments.getString(LISTENER)?.takeIf {
                    it.isNotBlank()
                },
                TestPrefsCleaner::class.java.name,
                KeepInFrontListener::class.java.name
            )
        arguments.putString(LISTENER, listeners.joinToString(","))
        super.onCreate(arguments)
    }

    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application =
        super.newApplication(cl, HiltTestApplication::class.java.name, context)

    private companion object {
        const val LISTENER = "listener"
    }
}
