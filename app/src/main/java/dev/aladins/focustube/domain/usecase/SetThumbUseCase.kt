package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.FeedbackRepository
import javax.inject.Inject

/**
 * Thumbs on a pick or in the player. Tapping the thumb a video already has takes it back; the other
 * thumb replaces it. Returns the thumb the video had before, so Undo can put it back.
 */
class SetThumbUseCase @Inject constructor(private val feedback: FeedbackRepository) {
    suspend operator fun invoke(personaId: Long, video: Video, thumb: Thumb): Thumb? {
        val before = feedback.get(personaId, video.id)
        feedback.set(personaId, video.id, video.channelId, if (before == thumb) null else thumb)
        return before
    }

    /** Undo: the video gets back the thumb it had ([before], or none). */
    suspend fun undo(personaId: Long, video: Video, before: Thumb?) =
        feedback.set(personaId, video.id, video.channelId, before)
}
