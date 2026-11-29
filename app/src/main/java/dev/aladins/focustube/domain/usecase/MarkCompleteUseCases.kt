package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.HistoryRepository
import javax.inject.Inject
import kotlin.time.Clock

/**
 * Marks a video complete for a persona (REQUIREMENTS.md, Library): it leaves that persona's feeds
 * at once and shows in History with a "Completed" tag. Watched state is not touched.
 */
class MarkCompleteUseCase @Inject constructor(private val history: HistoryRepository, private val clock: Clock) {
    suspend operator fun invoke(personaId: Long, video: Video) =
        history.markComplete(personaId, video.id, video.durationSeconds, clock.now())
}

/**
 * Undo of [MarkCompleteUseCase] (the snackbar's Undo, "Undo complete" in History, or the player
 * toggle): the video comes back to the feeds unless it was watched by playing, which never
 * changes. A video that was never played leaves History.
 */
class UndoCompleteUseCase @Inject constructor(private val history: HistoryRepository) {
    suspend operator fun invoke(personaId: Long, videoId: String) = history.undoComplete(personaId, videoId)
}
