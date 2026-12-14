package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.testing.FakeCaptionRepository
import dev.aladins.focustube.testing.FakeContentScoreRepository
import dev.aladins.focustube.testing.FakeContentScoreRepository.Companion.ok
import dev.aladins.focustube.testing.video
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Captions vs description input, groups of 8, the clickbait cap, the under-40 drop, the order, a failed group and saved scores. */
class JudgeContentUseCaseTest {
    private val captions = FakeCaptionRepository()
    private val scores = FakeContentScoreRepository()
    private val judge = JudgeContentUseCase(captions, scores, TrimCaptionsUseCase(ParseChaptersUseCase()))
    private val context = JudgeContext.ForYou("Learn guitar")

    private fun ranked(vararg ids: String) = ids.map {
        RankedPick(Candidate(video(it).copy(description = "About $it"), 1_000, null), "Title $it", Level.Beginner)
    }

    private suspend fun run(picks: List<RankedPick>, downloads: Int): List<RankedPick> {
        val reading = judge.read(picks.map { it.candidate.video }, downloads)
        val verdicts = judge.judge(1, context, FeedbackSummary(), picks.map { it.candidate }, reading)
        return JudgeContentUseCase.merge(picks, verdicts)
    }

    @Test
    fun theFirstVideosAreJudgedFromCaptions_theRestFromTheirDescription() = runTest {
        run(ranked("a", "b", "c"), downloads = 2)

        val inputs = scores.calls.single().second
        assertEquals(
            listOf(CaptionSource.Auto, CaptionSource.Auto, CaptionSource.Description),
            inputs.map {
                it.source
            }
        )
        assertEquals("said in a", inputs[0].text)
        assertEquals("About c", inputs[2].text)
    }

    @Test
    fun videosGoInGroupsOf8() = runTest {
        run(ranked(*(1..20).map { "v$it" }.toTypedArray()), downloads = 15)

        assertEquals(listOf(8, 8, 4), scores.calls.map { it.second.size })
    }

    @Test
    fun orderedByContentScore_tiesKeepTitleOrder_clickbaitCappedAt30_under40Dropped() = runTest {
        val fits = mapOf("a" to 60, "b" to 90, "c" to 60, "d" to 95, "e" to 39)
        scores.verdict = { _, input ->
            val id = input.candidate.video.id
            // "d" fits well but doesn't deliver what its title promises.
            ok(id, fit = fits.getValue(id), delivers = if (id == "d") 20 else 80)
        }

        val result = run(ranked("a", "b", "c", "d", "e"), downloads = 5)

        assertEquals(listOf("b", "a", "c"), result.map { it.candidate.video.id })
        assertTrue(result.all { it.contentChecked == true })
        assertEquals("Judged b", result.first().reason)
        // No level in the verdict: the title ranking's stays.
        assertEquals(Level.Beginner, result.first().level)
    }

    @Test
    fun aFailedGroup_staysInTitleOrder_afterTheJudgedOnes_markedRankedByTitle() = runTest {
        scores.failWhen = { inputs -> inputs.first().candidate.video.id == "v1" }
        val picks = ranked(*(1..10).map { "v$it" }.toTypedArray())

        val result = run(picks, downloads = 10)

        assertEquals(listOf("v9", "v10") + (1..8).map { "v$it" }, result.map { it.candidate.video.id })
        assertEquals(listOf(true, true) + List(8) { false }, result.map { it.contentChecked })
        assertEquals("Title v1", result[2].reason)
    }

    @Test
    fun savedScoresForTheSameContext_areReused_neverAskedAgain() = runTest {
        run(ranked("a", "b"), downloads = 2)
        run(ranked("a", "b", "c"), downloads = 3)

        assertEquals(
            listOf(listOf("a", "b"), listOf("c")),
            scores.calls.map { call ->
                call.second.map { it.candidate.video.id }
            }
        )
        // Another context is judged afresh.
        judge.judge(
            1,
            JudgeContext.Search("chords", null),
            FeedbackSummary(),
            ranked("a").map {
                it.candidate
            },
            judge.read(emptyList(), 0)
        )
        assertEquals(3, scores.calls.size)
    }

    @Test
    fun captionsPaused_everythingIsStillJudged_fromDescriptions() = runTest {
        captions.paused = true

        val result = run(ranked("a", "b"), downloads = 2)

        assertTrue(scores.calls.single().second.all { it.source == CaptionSource.Description })
        assertTrue(result.all { it.contentChecked == true })
        assertNull(result.firstOrNull { it.contentChecked == false })
    }
}
