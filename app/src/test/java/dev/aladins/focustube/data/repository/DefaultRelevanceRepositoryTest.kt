package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.remote.openai.prompts.ScoreVideosPrompt
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.ChannelQuery
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.testing.ChannelTestRig
import dev.aladins.focustube.testing.FakeOpenAiApi
import dev.aladins.focustube.testing.FakeYouTubeApi
import dev.aladins.focustube.testing.video
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scoring a persona's channel uploads against its goal, with a fake OpenAI. */
class DefaultRelevanceRepositoryTest {
    private val clock = object : Clock {
        override fun now() = Instant.parse("2026-11-29T12:00:00Z")
    }
    private val api = FakeYouTubeApi(clock = clock).apply {
        uploadsPerPage = 50
        uploadPages = 3
    }
    private val rig = ChannelTestRig(api = api, clock = clock)
    private val repo = rig.relevance
    private val openAi get() = rig.openAi

    /** Fred (150 uploads) for persona 1. */
    private suspend fun fred() {
        rig.repository.find(ChannelQuery.Handle("fred"))
        rig.repository.follow(1, "UC_fred")
        rig.repository.loadBackCatalog("UC_fred")
    }

    @Test
    fun scoresInBatchesOf50_andNeverAsksTwiceForTheSameGoal() = runTest {
        fred()
        assertEquals(150, repo.countUnscored(1, GOAL))
        assertEquals(AppResult.Success(150), repo.scoreUnscored(1, GOAL))
        assertEquals(3, openAi.scoringCalls)
        assertTrue(
            openAi.chatRequests.all {
                it.messages.last().content.lines().count { l -> l.matches(Regex("\\d+\\. .*")) } ==
                    50
            }
        )

        assertEquals(AppResult.Success(0), repo.scoreUnscored(1, GOAL))
        assertEquals(AppResult.Success(0), repo.scoreUnscored(1, "  learn WITH   fred ")) // same goal, other spacing
        assertEquals(3, openAi.scoringCalls)
        val scores = repo.observeScores(1, GOAL).first()
        assertEquals(150, scores.size)
        assertEquals(Level.Beginner, scores["fred-u0"]?.level)
        assertEquals(90, scores["fred-u0"]?.score)
    }

    @Test
    fun aNewGoalRescoresEverything_oldScoresStayUntilThen() = runTest {
        fred()
        repo.scoreUnscored(1, GOAL)
        assertTrue(repo.observeScores(1, "cooking pasta").first().values.none { it.isCurrent }) // old, still there
        assertEquals(150, repo.countUnscored(1, "cooking pasta"))
        repo.scoreUnscored(1, "cooking pasta")
        assertEquals(6, openAi.scoringCalls)
        val now = repo.observeScores(1, "cooking pasta").first()
        assertTrue(now.values.all { it.isCurrent })
        assertEquals(20, now["fred-u0"]?.score) // no shared words with the new goal
    }

    @Test
    fun scoresArePerPersona() = runTest {
        fred()
        rig.repository.follow(2, "UC_fred")
        repo.scoreUnscored(1, GOAL)
        assertEquals(150, repo.countUnscored(2, GOAL))
        assertTrue(repo.observeScores(2, GOAL).first().isEmpty())
    }

    @Test
    fun twoRunsAtOnceSendEachVideoOnce() = runTest {
        fred()
        listOf(async { repo.scoreUnscored(1, GOAL) }, async { repo.scoreUnscored(1, GOAL) }).awaitAll()
        assertEquals(3, openAi.scoringCalls)
    }

    @Test
    fun videosLeftOutAreAskedForOnceMore_thenSavedAsUnrelated() = runTest {
        rig.repository.find(ChannelQuery.Handle("fred"))
        rig.repository.follow(1, "UC_fred") // 50 uploads
        val keyword = FakeOpenAiApi.scoreByKeywords()
        // A model that always forgets the first video it is given.
        openAi.answer = { request -> keyword(request).replace(Regex("""\{"n":1,[^}]*\},?"""), "") }
        repo.scoreUnscored(1, GOAL)
        assertEquals(2, openAi.scoringCalls) // the batch, then the one it left out
        assertEquals(0, repo.observeScores(1, GOAL).first()["fred-u0"]?.score)
        assertEquals(0, repo.countUnscored(1, GOAL))
    }

    @Test
    fun anErrorKeepsWhatWasScored_andTheNextRunContinues() = runTest {
        fred()
        val keyword = FakeOpenAiApi.scoreByKeywords()
        openAi.answer = { request ->
            openAi.rejectKey = true // the next call fails
            keyword(request)
        }
        assertEquals(AppResult.Failure(AppError.OpenAiKeyRejected), repo.scoreUnscored(1, GOAL))
        assertEquals(100, repo.countUnscored(1, GOAL))

        openAi.rejectKey = false
        openAi.answer = keyword
        assertEquals(AppResult.Success(100), repo.scoreUnscored(1, GOAL))
    }

    @Test
    fun withoutAKeyNothingIsSent() = runTest {
        fred()
        rig.store.clearKey(ApiKey.OpenAi)
        assertEquals(AppResult.Failure(AppError.NoOpenAiKey), repo.scoreUnscored(1, GOAL))
        assertEquals(0, openAi.scoringCalls)
    }

    @Test
    fun promptCarriesGoalTitleChannelLengthAndAShortDescription() {
        val video = video("v1").copy(description = "x".repeat(400))
        val text = ScoreVideosPrompt.user("Learn\n  fingerstyle", listOf(video))
        val lines = text.lines()
        assertEquals("Goal: Learn fingerstyle", lines[0])
        assertEquals("1. Video v1 | Fingerstyle Fred | 11:04 | " + "x".repeat(150), lines[2])
    }

    private companion object {
        const val GOAL = "Learn with Fred"
    }
}
