package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.SummarySource
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.model.VideoSummary

/** Summarize results per video, shared by all personas (ARCHITECTURE "Summarize"). */
interface SummaryRepository {
    /** The saved summary of [videoId], written with the current prompt and under 30 days old; null if none. */
    suspend fun saved(videoId: String): VideoSummary?

    /** One OpenAI call writes [video]'s summary from [text] (captions or description), then saves it. */
    suspend fun summarize(video: Video, text: String, source: SummarySource): AppResult<VideoSummary>

    /** The 30-day rule: drops summaries written more than 30 days ago (their videos may then go too). */
    suspend fun removeStale()
}
