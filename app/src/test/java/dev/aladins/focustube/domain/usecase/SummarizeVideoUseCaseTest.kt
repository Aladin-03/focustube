package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.SummarySource
import dev.aladins.focustube.domain.model.SummaryStep
import dev.aladins.focustube.domain.model.VideoSummary
import dev.aladins.focustube.testing.FakeCaptionRepository
import dev.aladins.focustube.testing.FakeSettingsRepository
import dev.aladins.focustube.testing.FakeSummaryRepository
import dev.aladins.focustube.testing.video
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Summarize: a saved summary is reused, captions vs description, one download within the budget, no key, a failed call. */
class SummarizeVideoUseCaseTest {
    private val captions = FakeCaptionRepository()
    private val summaries = FakeSummaryRepository()
    private val settings = FakeSettingsRepository().apply { openAiKey.value = "test-openai-key" }
    private val summarize =
        SummarizeVideoUseCase(captions, summaries, settings, TrimCaptionsUseCase(ParseChaptersUseCase()))
    private val video = video("v1").copy(description = "All about the G chord.")

    @Test
    fun fromTheCaptions_withOneDownloadAskedOfTheCaptionBudget() = runTest {
        val steps = mutableListOf<SummaryStep>()
        val result = summarize(video) { steps += it }

        assertEquals(SummarySource.Captions, (result as AppResult.Success).value.source)
        assertEquals(listOf("said in v1" to SummarySource.Captions), summaries.calls)
        // One video, at most one download: the caption repository keeps the budget and the block.
        assertEquals(listOf(listOf("v1") to 1), captions.reads)
        assertEquals(listOf(SummaryStep.ReadingVideo, SummaryStep.Writing), steps)
    }

    @Test
    fun aSavedSummaryIsReused_free_evenWithoutAKey() = runTest {
        summarize(video)
        settings.openAiKey.value = null
        val again = summarize(video)

        assertTrue(again is AppResult.Success)
        assertEquals(1, summaries.calls.size)
        assertEquals(1, captions.reads.size)
    }

    @Test
    fun noCaptionTracks_isWrittenFromTheDescription() = runTest {
        captions.sourceFor = { CaptionSource.Description }
        val steps = mutableListOf<SummaryStep>()
        val result = summarize(video) { steps += it }
        // Known to have no captions: not "paused by YouTube".
        assertEquals(listOf(SummaryStep.ReadingVideo, SummaryStep.Writing), steps)

        assertEquals(SummarySource.Description, (result as AppResult.Success).value.source)
        assertEquals("described v1", summaries.calls.single().first)
    }

    @Test
    fun captionsPausedByYouTube_usesTheDescription_andSaysSo() = runTest {
        captions.paused = true
        val steps = mutableListOf<SummaryStep>()
        val result = summarize(video) { steps += it }

        assertEquals(SummarySource.Description, (result as AppResult.Success).value.source)
        assertEquals("All about the G chord.", summaries.calls.single().first)
        assertEquals(listOf(SummaryStep.ReadingVideo, SummaryStep.CaptionsPaused, SummaryStep.Writing), steps)
    }

    @Test
    fun noOpenAiKey_failsBeforeReadingAnything() = runTest {
        settings.openAiKey.value = null
        assertEquals(AppResult.Failure(AppError.NoOpenAiKey), summarize(video))
        assertTrue(captions.reads.isEmpty())
        assertTrue(summaries.calls.isEmpty())
    }

    @Test
    fun aFailedCall_isReturned_andNothingIsSaved_soTryAgainRunsAgain() = runTest {
        summaries.answer = { _, _, _ -> AppResult.Failure(AppError.OpenAiBadResponse) }
        assertEquals(AppResult.Failure(AppError.OpenAiBadResponse), summarize(video))
        summaries.answer =
            { v, _, source -> AppResult.Success(VideoSummary(v.id, listOf("a", "b", "c", "d"), null, source)) }
        assertTrue(summarize(video) is AppResult.Success)
        assertEquals(2, summaries.calls.size)
    }
}
