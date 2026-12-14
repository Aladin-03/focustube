package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.domain.model.CaptionResult
import dev.aladins.focustube.domain.model.Video

/** A video's trimmed captions for the AI (ARCHITECTURE "Caption reader"), saved once per video. */
interface CaptionRepository {
    /**
     * The saved captions of [video], or read now: tracks, the chosen track, trimmed, then saved. A
     * video without caption tracks gives its description (and chapters) instead, or
     * [CaptionResult.None] when that is blank. Blocked and network results are not saved. At most 4
     * reads run at a time; while the reader rests every read is `Blocked(Resting)` at once.
     */
    suspend fun captions(video: Video): CaptionResult

    /** The 30-day rule: drops captions read more than 30 days ago. */
    suspend fun removeStale()
}
