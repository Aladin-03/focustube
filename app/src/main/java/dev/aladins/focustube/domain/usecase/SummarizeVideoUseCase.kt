package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.SummarySource
import dev.aladins.focustube.domain.model.SummaryStep
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.model.VideoSummary
import dev.aladins.focustube.domain.repository.CaptionRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.repository.SummaryRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Summarize (ARCHITECTURE "Summarize"): a saved summary opens at once, free (even without a key).
 * Otherwise, with an OpenAI key: the saved captions, or one download within the caption budget
 * (it counts, and a block is respected), else the description and its chapters; then one OpenAI
 * call, saved per video. [onStep] tells the sheet where it is.
 */
class SummarizeVideoUseCase @Inject constructor(
    private val captions: CaptionRepository,
    private val summaries: SummaryRepository,
    private val settings: SettingsRepository,
    private val trim: TrimCaptionsUseCase
) {
    suspend operator fun invoke(video: Video, onStep: (SummaryStep) -> Unit = {}): AppResult<VideoSummary> {
        summaries.saved(video.id)?.let { return AppResult.Success(it) }
        if (!settings.observeHasKey(ApiKey.OpenAi).first()) return AppResult.Failure(AppError.NoOpenAiKey)
        onStep(SummaryStep.ReadingVideo)
        val reading = captions.read(listOf(video), downloads = 1)
        val found = reading.captions[video.id]
        val (text, source) =
            if (found != null && found.source != CaptionSource.Description) {
                found.text to SummarySource.Captions
            } else {
                // Only when YouTube held the captions back, not for a video known to have none.
                if (found == null && reading.paused) onStep(SummaryStep.CaptionsPaused)
                (found?.text ?: trim.description(video.description)) to SummarySource.Description
            }
        onStep(SummaryStep.Writing)
        return summaries.summarize(video, text, source)
    }
}
