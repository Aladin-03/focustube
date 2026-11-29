package dev.aladins.focustube.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GoalHashTest {
    private val goal = "Learn rock songs and pentatonic soloing. Intermediate."

    @Test
    fun forScoresIsUnchangedSince51_soSavedScoresStayValid() {
        // The hash Milestone 5.1 saved on the phone for this goal (video_relevance.goal_hash).
        assertEquals("d03e0dd7cbb9ad78", GoalHash.forScores(goal))
    }

    @Test
    fun caseAndSpacingDontMatter_forBoth() {
        val messy = "  learn ROCK songs   and pentatonic\nsoloing. intermediate. "
        assertEquals(GoalHash.forScores(goal), GoalHash.forScores(messy))
        assertEquals(GoalHash.forGoal(goal), GoalHash.forGoal(messy))
    }

    @Test
    fun forGoalIsTheGoalAlone_andDiffersPerGoal() {
        assertNotEquals(GoalHash.forScores(goal), GoalHash.forGoal(goal))
        assertNotEquals(GoalHash.forGoal(goal), GoalHash.forGoal("Learn fingerstyle guitar."))
        assertEquals(16, GoalHash.forGoal(goal).length)
    }
}
