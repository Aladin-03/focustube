package dev.aladins.focustube.core.ui

import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * The one mapping every screen uses (For you, roadmaps, AI search, region changes all show errors
 * through errorText), checked against the text in strings.xml.
 */
class ErrorTextResTest {
    private val strings = File("src/main/res/values/strings.xml").readText()

    private fun text(name: String) =
        Regex("<string name=\"$name\">(.*?)</string>").find(strings)!!.groupValues[1].replace("\\'", "'")

    @Test
    fun notEnoughQuotaHasOneGeneralText() {
        val res = errorTextRes(AppError.NotEnoughQuota)
        assertEquals(R.string.error_not_enough_quota_message, res.message)
        assertEquals(
            "Not enough of today's YouTube limit left. It resets at midnight Pacific.",
            text("error_not_enough_quota_message")
        )
        // No other error borrows it, and the mapping is the only place it's built.
        val others = listOf(AppError.QuotaExceeded, AppError.Network, AppError.NoResults, AppError.Unknown)
        others.forEach { assertNotEquals(res.message, errorTextRes(it).message) }
        val users = File("src/main/java").walkTopDown().filter {
            it.isFile &&
                it.readText().contains("error_not_enough_quota")
        }
        assertEquals(listOf("ErrorText.kt"), users.map { it.name }.toList())
    }
}
