package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.PlannedStage
import dev.aladins.focustube.domain.model.StageName
import dev.aladins.focustube.testing.PicksTestRig
import dev.aladins.focustube.testing.video
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Reading OpenAI's answers to the two roadmap prompts, including bad ones. */
class DefaultRoadmapRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.rig() = PicksTestRig(folder.root, backgroundScope)

    private val stages = listOf(
        PlannedStage(StageName.Beginner, "a", "x"),
        PlannedStage(StageName.Intermediate, "b", "y"),
        PlannedStage(StageName.Advanced, "c", "z")
    )
    private val candidates = (1..12).map { Candidate(video("c$it"), 5_000, null) }

    @Test
    fun planKeepsKnownNamesOnce_inLearningOrder_atMostFive_andFillsABlankSearch() = runTest {
        val rig = rig()
        rig.openAi.answer = {
            """{"stages":[{"name":"Advanced","learn":"c","search":"adv"},""" +
                """{"name":"Wizard","learn":"?","search":"w"},""" +
                """{"name":"beginner","learn":"a","search":"  "},{"name":"Beginner","learn":"dup","search":"d"},""" +
                """{"name":"Pro","learn":"e","search":"p"},{"name":"Intro","learn":"i","search":"i"},""" +
                """{"name":"Intermediate","learn":"b","search":"mid"}]}"""
        }
        val plan = (
            rig.roadmaps.plan(
                "Learn regression",
                "Learn",
                FeedbackSummary(),
                ContentLanguages.ENGLISH
            ) as AppResult.Success
            ).value
        assertEquals(
            listOf(StageName.Intro, StageName.Beginner, StageName.Intermediate, StageName.Advanced, StageName.Pro),
            plan.map { it.name }
        )
        assertEquals("Learn regression Beginner", plan[1].searchPhrase)
        assertEquals("a", plan[1].learnLine)
    }

    @Test
    fun fewerThanTwoUsableStagesIsAskedOnceMore_thenTooFewStages() = runTest {
        val rig = rig()
        rig.openAi.answer =
            { """{"stages":[{"name":"Beginner","learn":"a","search":"x"},{"name":"Nope","learn":"b","search":"y"}]}""" }
        assertEquals(
            AppResult.Failure(AppError.TooFewStages),
            rig.roadmaps.plan("t", "g", FeedbackSummary(), ContentLanguages.ENGLISH)
        )
        assertEquals(2, rig.openAi.chatRequests.size)
    }

    @Test
    fun assignFirstStageWins_atMostSix_unknownNumbersAndStagesDropped_shortStagesKeepWhatTheyHave() = runTest {
        val rig = rig()
        rig.openAi.answer = {
            fun v(vararg n: Int) = n.joinToString(",") { """{"n":$it,"reason":"r$it"}""" }
            """{"stages":[{"stage":2,"videos":[${v(1, 7, 8)}]},{"stage":9,"videos":[${v(9)}]},""" +
                """{"stage":1,"videos":[${v(1, 2, 3, 4, 5, 6, 9, 99)}]}]}"""
        }
        val result = (rig.roadmaps.assign("t", stages, candidates, emptyMap()) as AppResult.Success).value
        assertEquals(listOf("c1", "c2", "c3", "c4", "c5", "c6"), result[0].map { it.candidate.video.id })
        // c1 is already in stage 1: stage 2 keeps the other two.
        assertEquals(listOf("c7", "c8"), result[1].map { it.candidate.video.id })
        assertTrue(result[2].isEmpty())
        assertEquals("r7", result[1].first().reason)
    }

    @Test
    fun anAssignWithNoVideosAtAllIsAskedOnceMore_thenAnError() = runTest {
        val rig = rig()
        rig.openAi.answer = { """{"stages":[{"stage":1,"videos":[{"n":40,"reason":"r"}]}]}""" }
        assertEquals(
            AppResult.Failure(AppError.OpenAiBadResponse),
            rig.roadmaps.assign("t", stages, candidates, emptyMap())
        )
        assertEquals(2, rig.openAi.chatRequests.size)
    }

    @Test
    fun theAssignPromptSaysWhichStageFoundEachCandidate() = runTest {
        val rig = rig()
        rig.roadmaps.assign("t", stages, candidates.take(2), mapOf("c1" to 1))
        val prompt = rig.openAi.chatRequests.first().messages.last().content
        assertTrue(prompt.contains("Stages: 1. Beginner: a | 2. Intermediate: b | 3. Advanced: c"))
        assertTrue(prompt.contains("1. Video c1 | Fingerstyle Fred | 11:04 | 5K | 2 | "))
        assertTrue(prompt.contains("2. Video c2 | Fingerstyle Fred | 11:04 | 5K | yours | "))
    }
}
