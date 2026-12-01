package dev.aladins.focustube.core.ui

import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.Video

/** What Undo on a snackbar puts back after a row left a list (For you, a roadmap, AI search). */
sealed interface PickUndo {
    /** A thumbs down (or "Not for my goal"); [before] is the thumb the video had. */
    data class ThumbDown(val video: Video, val before: Thumb?) : PickUndo

    /** "Never show [channel]". */
    data class HiddenChannel(val channelId: String, val channelTitle: String) : PickUndo
}
