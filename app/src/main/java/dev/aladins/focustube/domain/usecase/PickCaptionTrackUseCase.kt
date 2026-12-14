package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.CaptionTrack
import dev.aladins.focustube.domain.model.baseLanguage
import javax.inject.Inject

/**
 * Chooses which caption track to read (ARCHITECTURE "Track choice"). Pure Kotlin.
 *
 * The video's own language comes first, then English; within a language a track a person wrote
 * wins over the auto-generated one; otherwise a written track, then the first one. The own
 * language is the auto track's language (YouTube generates it from the speech), else the audio
 * language the uploader set.
 */
class PickCaptionTrackUseCase @Inject constructor() {
    /** The chosen [track] and the language spoken in the video, when known. */
    data class Choice(val track: CaptionTrack, val spokenLanguage: String?)

    operator fun invoke(tracks: List<CaptionTrack>, audioLanguage: String? = null): Choice? {
        if (tracks.isEmpty()) return null
        val spoken = tracks.firstOrNull { it.isAuto }?.baseLanguage ?: audioLanguage?.let(::baseLanguage)
        val track =
            listOfNotNull(spoken, ENGLISH).distinct().firstNotNullOfOrNull { language ->
                tracks.firstOrNull { !it.isAuto && it.baseLanguage == language }
                    ?: tracks.firstOrNull { it.isAuto && it.baseLanguage == language }
            } ?: tracks.firstOrNull { !it.isAuto } ?: tracks.first()
        return Choice(track, spoken)
    }

    private companion object {
        const val ENGLISH = "en"
    }
}
