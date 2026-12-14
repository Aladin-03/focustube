package dev.aladins.focustube.testing

import dev.aladins.focustube.domain.model.CaptionResult
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.CaptionRepository

/** [CaptionRepository] that answers from [results] (None for any other video) and counts reads. */
class FakeCaptionRepository(var results: Map<String, CaptionResult> = emptyMap()) : CaptionRepository {
    val read = mutableListOf<String>()
    var staleRemoved = 0

    override suspend fun captions(video: Video): CaptionResult {
        read += video.id
        return results[video.id] ?: CaptionResult.None
    }

    override suspend fun removeStale() {
        staleRemoved++
    }
}
