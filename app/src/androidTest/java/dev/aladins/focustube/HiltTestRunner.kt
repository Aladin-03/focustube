package dev.aladins.focustube

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

/** Runs instrumented tests in Hilt's test application so tests can swap modules; cleans test preferences. */
class HiltTestRunner : AndroidJUnitRunner() {
    /** Adds [TestPrefsCleaner] to any listeners passed with `-e listener`. */
    override fun onCreate(arguments: Bundle) {
        val listeners =
            listOfNotNull(arguments.getString(LISTENER)?.takeIf { it.isNotBlank() }, TestPrefsCleaner::class.java.name)
        arguments.putString(LISTENER, listeners.joinToString(","))
        super.onCreate(arguments)
    }

    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application =
        super.newApplication(cl, HiltTestApplication::class.java.name, context)

    private companion object {
        const val LISTENER = "listener"
    }
}
