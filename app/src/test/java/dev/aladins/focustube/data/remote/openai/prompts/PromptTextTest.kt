package dev.aladins.focustube.data.remote.openai.prompts

import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.PlannedStage
import dev.aladins.focustube.domain.model.StageName
import dev.aladins.focustube.testing.video
import org.junit.Assert.assertEquals
import org.junit.Test

/** The candidate lines every ranking prompt sends; For you and roadmap prompts are pinned byte for byte. */
class PromptTextTest {
    private val long = Candidate(
        video("a").copy(title = "Travis | picking\nlesson", channelTitle = "Fred", description = "x".repeat(250)),
        subscriberCount = 48_200,
        country = null
    )
    private val short =
        Candidate(
            video("b", isShort = true).copy(title = "Quick", channelTitle = "Ana", description = "Tip"),
            null,
            null
        )

    @Test
    fun rankPicksPromptTextIsUnchanged() {
        assertEquals(
            "Goal: Learn\n" +
                "Candidates (n. title | channel | length | subscribers | description start):\n" +
                "1. Travis / picking lesson | Fred | 11:04 | 48K | ${"x".repeat(200)}\n" +
                "2. Quick | Ana | 0:45 Short | hidden | Tip\n",
            RankPicksPrompt.user("Learn", FeedbackSummary(), listOf(long, short))
        )
    }

    @Test
    fun assignRoadmapPromptTextIsUnchanged() {
        assertEquals(
            "Topic: Regression\n" +
                "Stages: 1. Beginner: Basics | 2. Advanced: More\n" +
                "Candidates (n. title | channel | length | subscribers | found for stage | description start):\n" +
                "1. Travis / picking lesson | Fred | 11:04 | 48K | 2 | ${"x".repeat(200)}\n" +
                "2. Quick | Ana | 0:45 Short | hidden | yours | Tip\n",
            AssignRoadmapPrompt.user(
                "Regression",
                listOf(PlannedStage(StageName.Beginner, "Basics", "b"), PlannedStage(StageName.Advanced, "More", "m")),
                listOf(long, short),
                mapOf("a" to 2)
            )
        )
    }

    @Test
    fun rankSearchPromptMarksYourChannelsAndReadsWithOrWithoutAGoal() {
        val liked = FeedbackSummary(liked = listOf(video("l").copy(title = "Liked one", channelTitle = "Ana")))
        val withGoal = RankSearchPrompt.user(
            "travis  picking",
            "Learn guitar",
            liked,
            listOf(long, short),
            yours = setOf(short.video.channelId)
        )
        assertEquals(
            "Search: travis picking\n" +
                "Goal: Learn guitar\n" +
                "Liked (title | channel):\n- Liked one | Ana\n" +
                "Candidates (n. title | channel | length | subscribers | your channel | description start):\n" +
                "1. Travis / picking lesson | Fred | 11:04 | 48K | yours | ${"x".repeat(200)}\n" +
                "2. Quick | Ana | 0:45 Short | hidden | yours | Tip\n",
            withGoal
        )
        val goalLess = RankSearchPrompt.user("sourdough", null, liked, listOf(short), yours = emptySet())
        assertEquals(
            "Search: sourdough\nGoal: none\n" +
                "Candidates (n. title | channel | length | subscribers | your channel | description start):\n" +
                "1. Quick | Ana | 0:45 Short | hidden | - | Tip\n",
            goalLess
        )
        assertEquals(
            true,
            RankSearchPrompt.system(15).contains("Include at least 3 videos from channels under 100K subscribers")
        )
    }

    @Test
    fun rankedAnswersKeepKnownNumbersOnce_inOrder_atMostTheLimit() {
        val candidates = (1..20).map { Candidate(video("c$it"), 5_000, null) }
        val answer =
            RankAnswer((listOf(3, 99, 3, 0, 1) + (5..20)).map { RankItem(it, "Why $it", "advanced") } + RankItem(2, ""))
        val ranked = answer.toRanked(candidates, limit = 15)
        assertEquals(15, ranked.size)
        assertEquals(listOf("c3", "c1", "c5"), ranked.take(3).map { it.candidate.video.id })
        assertEquals(emptyList<Any>(), RankAnswer().toRanked(candidates, 15))
    }
}
