package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.testing.PicksTestRig
import dev.aladins.focustube.testing.video
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Reading OpenAI's answers to the two picks prompts, and the page count. */
class DefaultPicksRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.rig() = PicksTestRig(folder.root, backgroundScope)

    private val candidates = (1..20).map { Candidate(video("v$it"), 5_000, null) }

    @Test
    fun phrasesAreCleanedDeduplicatedAndCapped_badJsonIsAskedOnceMore() = runTest {
        val rig = rig()
        var calls = 0
        rig.openAi.answer = {
            calls++
            val good = """{"phrases":["  Pentatonic  box ","pentatonic box","a|b","", "e", "f", "g"]}"""
            if (calls == 1) "oops" else good
        }
        val english = List(4) { LanguageGroup.ENGLISH }
        assertEquals(
            AppResult.Success(listOf("Pentatonic box", "a/b", "e", "f").map { it to LanguageGroup.ENGLISH }),
            rig.picks.writePhrases("Learn", FeedbackSummary(), emptyList(), english, ContentLanguages.ENGLISH)
        )
        assertEquals(2, calls)
    }

    @Test
    fun rankKeepsOpenAisOrder_dropsUnknownAndRepeatedNumbers_andReadsLevels() = runTest {
        val rig = rig()
        val items = listOf(3, 99, 3, 1, 0) + (5..20).toList()
        rig.openAi.answer = {
            """{"items":[${items.joinToString(",") { """{"n":$it,"reason":"Why $it","level":"INTERMEDIATE"}""" }}]}"""
        }
        val ranked = (rig.picks.rank("Learn", FeedbackSummary(), candidates, limit = 36) as AppResult.Success).value
        assertEquals(listOf("v3", "v1", "v5"), ranked.take(3).map { it.candidate.video.id })
        assertEquals(RankedPick(candidates[2], "Why 3", Level.Intermediate), ranked.first())
        assertEquals(18, ranked.size)
    }

    @Test
    fun aRankAnswerWithTooFewPicksIsAskedOnceMore_thenItsAnError() = runTest {
        val rig = rig()
        rig.openAi.answer = { """{"items":[{"n":1,"reason":"Only one"}]}""" }
        assertEquals(
            AppResult.Failure(AppError.OpenAiBadResponse),
            rig.picks.rank("Learn", FeedbackSummary(), candidates, limit = 36)
        )
        assertEquals(2, rig.openAi.chatRequests.size)

        // With fewer candidates than a page, fewer picks are fine.
        assertEquals(
            1,
            (rig.picks.rank("Learn", FeedbackSummary(), candidates.take(1), 36) as AppResult.Success).value.size
        )
    }

    private val sixty = (1..60).map { Candidate(video("c$it"), 5_000, null) }

    private fun items(numbers: List<Int>) =
        """{"items":[${numbers.joinToString(",") { """{"n":$it,"reason":"Why $it","level":"beginner"}""" }}]}"""

    @Test
    fun fewerThan24_asksOnceMoreAboutTheRest_andAddsThemAfter() = runTest {
        val rig = rig()
        var call = 0
        rig.openAi.answer = { request ->
            call++
            // First: 14 picks. Second: it only sees the 46 it didn't choose, renumbered 1..46.
            if (call == 1) items((1..14).toList()) else items(listOf(1, 2, 3, 4, 5))
        }
        val ranked = (
            rig.picks.rank(
                "Learn",
                FeedbackSummary(),
                sixty,
                limit = 36,
                topUpBelow = 24
            ) as AppResult.Success
            ).value
        assertEquals(19, ranked.size)
        assertEquals((1..19).map { "c$it" }, ranked.map { it.candidate.video.id })
        assertEquals(2, rig.openAi.chatRequests.size)
        val second = rig.openAi.chatRequests[1]
        assertEquals(46, second.messages.last().content.lines().count { Regex("""\d+\. .*""").matches(it) })
        assertTrue(second.messages.first().content.contains("pick up to 22"))
        assertTrue(second.messages.first().content.contains("at least 9 videos from channels under 100K subscribers"))
    }

    @Test
    fun aFailedTopUpKeepsTheFirstAnswer_andEnoughMeansNoSecondCall() = runTest {
        val rig = rig()
        var call = 0
        rig.openAi.answer = {
            call++
            if (call == 1) items((1..14).toList()) else "not json"
        }
        val kept = (rig.picks.rank("Learn", FeedbackSummary(), sixty, 36, topUpBelow = 24) as AppResult.Success).value
        assertEquals(14, kept.size)
        assertEquals(3, rig.openAi.chatRequests.size) // 1 + the top-up and its one retry

        rig.openAi.chatRequests.clear()
        rig.openAi.answer = { items((1..30).toList()) }
        assertEquals(
            30,
            (rig.picks.rank("Learn", FeedbackSummary(), sixty, 36, topUpBelow = 24) as AppResult.Success).value.size
        )
        assertEquals(1, rig.openAi.chatRequests.size)
    }

    @Test
    fun pagesShownBelongToOneBatch() = runTest {
        val rig = rig()
        assertEquals(1, rig.picks.observePagesShown(1, batchId = 7).first())
        rig.picks.setPagesShown(1, batchId = 7, pages = 3)
        assertEquals(3, rig.picks.observePagesShown(1, 7).first())
        assertEquals(1, rig.picks.observePagesShown(1, 8).first()) // a new batch starts at 1
        assertEquals(1, rig.picks.observePagesShown(2, 7).first()) // per persona
    }
}
