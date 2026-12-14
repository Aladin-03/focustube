package dev.aladins.focustube.testing

import dev.aladins.focustube.domain.model.CaptionReading
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.model.VideoCaptions
import dev.aladins.focustube.domain.repository.CaptionRepository

/**
 * [CaptionRepository] that "downloads" auto captions for the first `downloads` videos asked for
 * (none while [paused]), and records what each build asked. [sourceFor] can make a video one
 * without caption tracks (its description comes back instead).
 */
class FakeCaptionRepository(var paused: Boolean = false) : CaptionRepository {
    var sourceFor: (Video) -> CaptionSource = { CaptionSource.Auto }

    /** Per read: the video ids asked for and the downloads allowed. */
    val reads = mutableListOf<Pair<List<String>, Int>>()
    var staleRemoved = 0

    override suspend fun read(
        videos: List<Video>,
        downloads: Int,
        onProgress: (done: Int, total: Int, paused: Boolean) -> Unit
    ): CaptionReading {
        reads += videos.map { it.id } to downloads
        val first = videos.distinctBy { it.id }.take(downloads)
        onProgress(first.size, first.size, paused)
        if (paused) return CaptionReading(emptyMap(), 0, paused = true)
        val captions = first.associate {
            val source = sourceFor(it)
            val text = if (source == CaptionSource.Description) "described ${it.id}" else "said in ${it.id}"
            it.id to VideoCaptions(it.id, source, "en", "en", text)
        }
        return CaptionReading(captions, captions.size, paused = false)
    }

    override suspend fun removeStale() {
        staleRemoved++
    }
}
