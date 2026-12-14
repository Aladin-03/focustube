package dev.aladins.focustube.data.remote.openai.prompts

import dev.aladins.focustube.data.repository.GoalHash
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.JudgeInput
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.PlannedStage
import dev.aladins.focustube.domain.model.StageName
import dev.aladins.focustube.testing.video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The answer's valid items only; the prompt names the context and the text's source; one hash per context. */
class JudgeContentPromptTest {
    private val inputs =
        listOf(
            JudgeInput(Candidate(video("a"), 1_000, null), CaptionSource.Auto, "said in a"),
            JudgeInput(Candidate(video("b"), 1_000, null), CaptionSource.Description, "")
        )

    @Test
    fun keepsKnownNumbersOnce_withScoresInRange_andAReason() {
        val answer =
            JudgeAnswer(
                listOf(
                    JudgeItem(1, 80, 30, "Beginner", " Shows  the chord ", listOf("EN", "hi", "en")),
                    JudgeItem(1, 10, 10, null, "again"),
                    JudgeItem(2, 120, 50, null, "too high"),
                    JudgeItem(3, 50, 50, null, "unknown")
                )
            )

        val verdicts = answer.toVerdicts(inputs)

        assertEquals(1, verdicts.size)
        with(verdicts.single()) {
            assertEquals("a", videoId)
            assertEquals(Level.Beginner, level)
            assertEquals("Shows the chord", reason)
            assertEquals(listOf("en", "hi"), languages)
            // Delivers under 40: capped at 30.
            assertEquals(30, score)
        }
    }

    @Test
    fun thePromptCarriesTheStageAndLevel_andMarksDescriptions() {
        val stage = JudgeContext.Stage(
            "Blues licks",
            PlannedStage(StageName.Beginner, "First box licks", "blues licks")
        )
        val user = JudgeContentPrompt.user(stage, FeedbackSummary(), inputs)

        assertTrue(user.contains("Stage: Beginner (this is its level)"))
        assertTrue(user.contains("CAPTIONS:\nsaid in a"))
        assertTrue(user.contains("DESCRIPTION:\n(none)"))
        assertTrue(JudgeContentPrompt.system(stage).contains("above or below the level"))
    }

    @Test
    fun eachContextHasItsOwnHash() {
        val goal = GoalHash.forContent(JudgeContext.ForYou("Learn guitar"))
        assertEquals(goal, GoalHash.forContent(JudgeContext.ForYou("  learn   GUITAR ")))
        assertNotEquals(goal, GoalHash.forContent(JudgeContext.Search("Learn guitar", null)))
    }

    @Test
    fun v2_fromADescriptionOnly_noLanguageUnlessTheSpokenOneIsClear() {
        assertEquals(2, JudgeContentPrompt.VERSION)
        val system = JudgeContentPrompt.system(JudgeContext.ForYou("Learn guitar"))
        assertTrue(system.contains("With only a DESCRIPTION"))
        assertTrue(system.contains("else []"))
    }
}
