package dev.aladins.focustube.testing

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.SummarySource
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.model.VideoSummary
import dev.aladins.focustube.domain.repository.SummaryRepository

/**
 * In-memory [SummaryRepository]: [summarize] answers with [answer] (by default 4 points from the
 * text) and saves it; every call is recorded in [calls] (the text and source sent).
 */
class FakeSummaryRepository(
    var answer: (Video, String, SummarySource) -> AppResult<VideoSummary> = { video, text, source ->
        AppResult.Success(VideoSummary(video.id, List(4) { "Point ${it + 1} of $text" }, null, source))
    }
) : SummaryRepository {
    val saved = mutableMapOf<String, VideoSummary>()
    val calls = mutableListOf<Pair<String, SummarySource>>()
    var staleRemoved = 0

    override suspend fun saved(videoId: String): VideoSummary? = saved[videoId]

    override suspend fun summarize(video: Video, text: String, source: SummarySource): AppResult<VideoSummary> {
        calls += text to source
        return answer(video, text, source).also { if (it is AppResult.Success) saved[video.id] = it.value }
    }

    override suspend fun removeStale() {
        staleRemoved++
    }
}
