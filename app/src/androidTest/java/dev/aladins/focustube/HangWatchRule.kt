package dev.aladins.focustube

import android.util.Log
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Fails a test that runs longer than [limit] instead of letting it hang the whole on-device run,
 * and writes every thread's stack to logcat (tag `HangWatch`) so the cause can be read afterwards.
 *
 * The test runs on its own thread: a thread blocked on a lock can't be interrupted, so a stuck one
 * is left behind and the run moves on to the next test.
 */
class HangWatchRule(private val limit: Duration = 60.seconds) : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            val failure = AtomicReference<Throwable?>()
            val runner = Thread({
                try {
                    base.evaluate()
                } catch (t: Throwable) {
                    failure.set(t)
                }
            }, "test-${description.methodName}")
            runner.isDaemon = true
            runner.start()
            runner.join(limit.inWholeMilliseconds)
            if (runner.isAlive) {
                logAllThreads(description)
                throw AssertionError(
                    "${description.displayName} took more than $limit. Every thread's stack is in logcat " +
                        "(tag $TAG). The stuck thread:\n" + runner.stackTrace.joinToString("\n") { "  at $it" }
                )
            }
            failure.get()?.let { throw it }
        }
    }

    private fun logAllThreads(description: Description) {
        Log.e(TAG, "Stuck: ${description.displayName}")
        Thread.getAllStackTraces().forEach { (thread, stack) ->
            // One entry per thread keeps each under logcat's line limit.
            Log.e(TAG, "\"${thread.name}\" ${thread.state}\n" + stack.joinToString("\n") { "  at $it" })
        }
    }

    private companion object {
        const val TAG = "HangWatch"
    }
}
