package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.testing.PicksTestRig
import dev.aladins.focustube.testing.video
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
        assertEquals(
            AppResult.Success(listOf("Pentatonic box", "a/b", "e", "f")),
            rig.picks.writePhrases("Learn", FeedbackSummary(), emptyList(), count = 4)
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
