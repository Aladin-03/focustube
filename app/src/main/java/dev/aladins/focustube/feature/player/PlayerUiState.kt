package dev.aladins.focustube.feature.player

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Chapter
import dev.aladins.focustube.domain.model.SummaryStep
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.model.VideoSummary
import dev.aladins.focustube.domain.model.currentIndex

/** Everything the player (14, 15) shows. */
data class PlayerUiState(
    val videoId: String,
    val video: Video? = null,
    val personaName: String? = null,
    /** True until details and the saved resume position are loaded. */
    val isLoading: Boolean = true,
    /** Loading details failed (only possible when the video wasn't saved). */
    val error: AppError? = null,
    /** The video ended: FocusTube's own end state covers the player. */
    val hasEnded: Boolean = false,
    /** YouTube's player refused the video (not embeddable, removed...). */
    val isUnplayable: Boolean = false,
    /** No internet: the player can't load, so the offline message covers it. */
    val isOffline: Boolean = false,
    /** Changes when the phone comes back online, so the player loads again (at [positionSeconds]). */
    val playerKey: Int = 0,
    /** Where playback is (starts at the saved position for a video not yet watched). */
    val positionSeconds: Float = 0f,
    /** In the current persona's Watch later. */
    val isInWatchLater: Boolean = false,
    /** The current persona marked it complete. */
    val isCompleted: Boolean = false,
    /** The persona has a goal: the thumbs show (they teach its picks). */
    val canRate: Boolean = false,
    /** The persona's thumb on this video, if any. */
    val thumb: Thumb? = null,
    /** The video's chapters, read from its description (v1.1, card 26); empty when it has none. */
    val chapters: List<Chapter> = emptyList(),
    /** The Chapters card is collapsed (remembered app-wide). */
    val chaptersCollapsed: Boolean = false,
    /** The Summarize run of this video (v1.1, sheet 25): null before the first tap. */
    val summary: SummaryState? = null,
    /** The summary sheet is open. */
    val isSummaryOpen: Boolean = false
) {
    val isShort: Boolean get() = video?.isShort == true

    /** The chapter playing now (from the position the player reports), or -1. */
    val currentChapter: Int get() = chapters.currentIndex(positionSeconds)
}

/** Where Summarize is: working (with its step, and whether YouTube paused captions), done, or failed. */
sealed interface SummaryState {
    data class Working(val step: SummaryStep, val captionsPaused: Boolean = false) : SummaryState

    data class Ready(val summary: VideoSummary) : SummaryState

    /** [AppError.NoOpenAiKey] shows the missing-key screen; anything else Try again. */
    data class Failed(val error: AppError) : SummaryState
}

/** Everything the player screen can report or ask for. */
data class PlayerActions(
    val onBack: () -> Unit,
    val onProgress: (Float) -> Unit,
    val onPaused: () -> Unit,
    val onEnded: () -> Unit,
    val onReplay: () -> Unit,
    val onUnplayable: () -> Unit,
    val onToggleWatchLater: () -> Unit,
    val onToggleComplete: () -> Unit,
    /** Thumbs up or down (personas with a goal). */
    val onThumb: (Thumb) -> Unit,
    /** Opens the video's channel page. */
    val onOpenChannel: (String) -> Unit,
    /** Opens Settings at a key that's missing or was refused. */
    val onAddKey: (ApiKey) -> Unit = {},
    /** Opens the guide for getting a key (from the summary sheet's missing-key screen). */
    val onHowToGet: (ApiKey) -> Unit = {},
    /** A chapter was tapped: the player jumps to [Float] seconds (the screen seeks the player itself). */
    val onSeek: (Float) -> Unit = {},
    /** Collapses or opens the Chapters card. */
    val onToggleChapters: () -> Unit = {},
    /** Opens the summary sheet, starting Summarize unless it is done or running (also Try again). */
    val onSummarize: () -> Unit = {},
    val onDismissSummary: () -> Unit = {}
)
