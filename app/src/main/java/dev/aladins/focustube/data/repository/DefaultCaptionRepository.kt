package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.dao.CaptionDao
import dev.aladins.focustube.data.local.entity.VideoCaptionEntity
import dev.aladins.focustube.data.remote.captions.CaptionDebugSwitch
import dev.aladins.focustube.data.remote.captions.CaptionReader
import dev.aladins.focustube.data.remote.captions.CaptionRestRule
import dev.aladins.focustube.domain.model.BlockedReason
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** [CaptionRepository] on [CaptionReader] (no key, no units), saved in `video_caption`. */
@Singleton
class DefaultCaptionRepository @Inject constructor(
    private val reader: CaptionReader,
    private val dao: CaptionDao,
    private val pickTrack: PickCaptionTrackUseCase,
    private val trim: TrimCaptionsUseCase,
    private val debugSwitch: CaptionDebugSwitch,
    private val clock: Clock
) : CaptionRepository {
    private val rest = CaptionRestRule(clock)
    private val reads = Semaphore(PARALLEL_READS)

    override suspend fun captions(video: Video): CaptionResult {
        if (debugSwitch.forceFail) return CaptionResult.Blocked(BlockedReason.ForcedOff)
        saved(video.id)?.let { return it }
        if (rest.isResting()) return CaptionResult.Blocked(BlockedReason.Resting)
        val result = reads.withPermit { read(video) }
        rest.record(result)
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
        const val PARALLEL_READS = 4
        const val NONE = "NONE"
        val MAX_AGE = 30.days
    }
}
