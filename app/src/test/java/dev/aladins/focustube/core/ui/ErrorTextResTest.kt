package dev.aladins.focustube.core.ui

import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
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

    private val allErrors = listOf(
        AppError.Network, AppError.QuotaExceeded, AppError.NotEnoughQuota, AppError.NoYouTubeKey,
        AppError.YouTubeKeyRejected, AppError.NoOpenAiKey, AppError.OpenAiKeyRejected, AppError.OpenAiBusy,
        AppError.OpenAiBadResponse, AppError.NoResults, AppError.NotFound, AppError.Server(500), AppError.Unknown
    )

    private fun name(id: Int) = R.string::class.java.fields.first { it.getInt(null) == id }.name

    /** The one-line form a screen shows, built as errorText builds it, from strings.xml. */
    private fun line(error: AppError): String = errorTextRes(error).let { res ->
        res.line?.let { text(name(it)) } ?: oneLine(text(name(res.title)), text(name(res.message)))
    }

    @Test
    fun theOneLineFormsThatRepeatedThemselvesReadOnce() {
        assertEquals(
            "Not enough of today's YouTube limit left. It resets at midnight Pacific.",
            line(AppError.NotEnoughQuota)
        )
        assertEquals("OpenAI is busy or your account is out of credit. Try again later.", line(AppError.OpenAiBusy))
        assertEquals(
            "You're offline. Saved videos still work. Connect to the internet to get new ones.",
            line(AppError.Network)
        )
    }

    @Test
    fun noOneLineFormRepeatsAThreeWordRunOrHasADoubleFullStop() {
        allErrors.forEach { error ->
            val line = line(error)
            assertFalse(line, line.contains(".."))
            val words = line.lowercase().split(Regex("[^a-z']+")).filter { it.isNotBlank() }
            val runs = words.windowed(3).map { it.joinToString(" ") }
            val repeated = runs.groupBy { it }.filterValues { it.size > 1 }.keys
            assertTrue("$error repeats $repeated: $line", repeated.isEmpty())
        }
    }

    @Test
    fun oneLineDropsATitlesOwnFullStop() {
        assertEquals("A. B", oneLine("A.", "B"))
        assertEquals("A. B", oneLine("A", "B"))
    }
}
