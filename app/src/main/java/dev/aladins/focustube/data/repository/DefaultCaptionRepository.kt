package dev.aladins.focustube.data.repository

import android.util.Log
import dev.aladins.focustube.BuildConfig
import dev.aladins.focustube.data.local.dao.CaptionDao
import dev.aladins.focustube.data.local.entity.VideoCaptionEntity
import dev.aladins.focustube.data.remote.captions.CaptionBudget
import dev.aladins.focustube.data.remote.captions.CaptionDebugSwitch
import dev.aladins.focustube.data.remote.captions.CaptionReader
import dev.aladins.focustube.domain.model.CaptionReading
import dev.aladins.focustube.domain.model.CaptionResult
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.model.VideoCaptions
import dev.aladins.focustube.domain.repository.CaptionRepository
import dev.aladins.focustube.domain.usecase.PickCaptionTrackUseCase
import dev.aladins.focustube.domain.usecase.TrimCaptionsUseCase
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * [CaptionRepository] on [CaptionReader] (no key, no units), saved in `video_caption`, within
 * [CaptionBudget]. Uses the faster CachedKey route (the reader falls back to the full route).
 */
@Singleton
class DefaultCaptionRepository @Inject constructor(
    private val reader: CaptionReader,
    private val dao: CaptionDao,
    private val pickTrack: PickCaptionTrackUseCase,
    private val trim: TrimCaptionsUseCase,
    private val budget: CaptionBudget,
    private val debugSwitch: CaptionDebugSwitch,
    private val clock: Clock
) : CaptionRepository {
    private val downloadsNow = Semaphore(PARALLEL_DOWNLOADS)

    override suspend fun read(
        videos: List<Video>,
        downloads: Int,
        onProgress: (done: Int, total: Int, paused: Boolean) -> Unit
    ): CaptionReading {
        val unique = videos.distinctBy { it.id }
        val first = unique.take(downloads.coerceAtLeast(0))
        if (debugSwitch.forceFail) {
            onProgress(0, first.size, true)
            return CaptionReading(emptyMap(), downloads = 0, paused = true)
        }
        val found = mutableMapOf<String, VideoCaptions>()
        val savedIds = mutableSetOf<String>()
        for (video in unique) {
            val saved = saved(video.id) ?: continue
            savedIds += video.id
            if (saved is CaptionResult.Found) found[video.id] = saved.captions
        }
        val wanted = first.filterNot { it.id in savedIds }
        budget.restore()
        val build = budget.startBuild(wanted.size)
        var done = first.size - wanted.size
        var denied = false
        var made = 0
        val lock = Any()
        onProgress(done, first.size, budget.isBlocked)
        coroutineScope {
            wanted.map { video ->
                async {
                    val result = downloadsNow.withPermit { download(video, build) }
                    synchronized(lock) {
                        done++
                        when (result) {
                            null -> denied = true

                            else -> {
                                made++
                                (result as? CaptionResult.Found)?.let { found[video.id] = it.captions }
                            }
                        }
                        onProgress(done, first.size, denied || budget.isBlocked)
                    }
                }
            }.awaitAll()
        }
        if (made > 0) budget.save()
        val reading = CaptionReading(found, made, paused = denied || budget.isBlocked)
        if (BuildConfig.DEBUG) {
            Log.i(
                LOG_TAG,
                "BUILD videos=${unique.size} first=${first.size} saved=${savedIds.size} downloads=$made " +
                    "captions=${found.size} paused=${reading.paused} blocked=${budget.isBlocked}"
            )
        }
        return reading
    }

    /** One download if the budget allows it (null when it doesn't), saved when it gave an answer. */
    private suspend fun download(video: Video, build: CaptionBudget.Build): CaptionResult? {
        val take = budget.take(build)
        if (!take.allowed) return null
        val result = read(video)
        budget.record(take, result)
        when (result) {
            is CaptionResult.Found -> save(result.captions)
            CaptionResult.None -> dao.upsert(VideoCaptionEntity(video.id, NONE, null, "", now()))
            else -> Unit
        }
        return result
    }

    override suspend fun removeStale() {
        dao.deleteOlderThan((clock.now() - MAX_AGE).toEpochMilliseconds())
    }

    private suspend fun saved(videoId: String): CaptionResult? {
        val row = dao.get(videoId)?.takeIf { it.fetchedAt >= (clock.now() - MAX_AGE).toEpochMilliseconds() }
            ?: return null
        val source = CaptionSource.entries.firstOrNull { it.name.uppercase() == row.source }
            ?: return CaptionResult.None
        return CaptionResult.Found(
            VideoCaptions(videoId, source, row.language, spokenLanguage(source, row.language), row.text)
        )
    }

    private suspend fun read(video: Video): CaptionResult {
        val tracks =
            when (val listing = reader.listTracks(video.id)) {
                is CaptionReader.Listing.Failed -> return listing.result
                is CaptionReader.Listing.Tracks -> listing.tracks
            }
        val choice = pickTrack(tracks, video.audioLanguage) ?: return fromDescription(video)
        return when (val text = reader.readText(choice.track)) {
            is CaptionReader.Text.Failed -> text.result

            is CaptionReader.Text.Lines ->
                CaptionResult.Found(
                    VideoCaptions(
                        videoId = video.id,
                        source = if (choice.track.isAuto) CaptionSource.Auto else CaptionSource.Manual,
                        language = choice.track.languageCode,
                        spokenLanguage = choice.spokenLanguage,
                        text = trim.captions(text.lines)
                    )
                )
        }
    }

    /** No caption tracks: the description and its chapters, when there is one. */
    private fun fromDescription(video: Video): CaptionResult {
        val text = trim.description(video.description)
        if (text.isEmpty()) return CaptionResult.None
        return CaptionResult.Found(
            VideoCaptions(video.id, CaptionSource.Description, video.audioLanguage, video.audioLanguage, text)
        )
    }

    private suspend fun save(captions: VideoCaptions) = dao.upsert(
        VideoCaptionEntity(
            videoId = captions.videoId,
            source = captions.source.name.uppercase(),
            language = captions.language,
            text = captions.text,
            fetchedAt = now()
        )
    )

    /** A saved auto track's or description's language is the spoken one; a written track's may be a translation. */
    private fun spokenLanguage(source: CaptionSource, language: String?): String? =
        language.takeIf { source != CaptionSource.Manual }

    private fun now() = clock.now().toEpochMilliseconds()

    private companion object {
        const val PARALLEL_DOWNLOADS = 2
        const val NONE = "NONE"
        const val LOG_TAG = "FocusTubeCaptions"
        val MAX_AGE = 30.days
    }
}
