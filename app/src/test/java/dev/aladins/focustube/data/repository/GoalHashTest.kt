package dev.aladins.focustube.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GoalHashTest {
    private val goal = "Learn rock songs and pentatonic soloing. Intermediate."

    @Test
    fun forScoresIsPinned_soSavedScoresOnlyGoStaleOnPurpose() {
        // goal|v<prompt version>|<model>, as since Milestone 5.1. It was "d03e0dd7cbb9ad78" with
        // gpt-4.1-mini; the switch to gpt-6-luna (Milestone 9) makes those scores get redone once.
        assertEquals("4530f04ea1cbe201", GoalHash.forScores(goal))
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
