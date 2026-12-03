package dev.aladins.focustube.domain.model

/** Which videos a list leaves out: For you and AI search hide everything, a roadmap keeps progress. */
enum class HideRule {
    /** Watched, completed, thumbs down and hidden channels (For you, AI search). */
    HideAll,

    /** Thumbs down and hidden channels only: watched and completed videos stay, with their tags (roadmaps). */
    KeepProgress
}

/**
 * Everything a persona doesn't want to see again (ARCHITECTURE "Hidden set"): videos watched past
 * half or marked complete, videos given a thumbs down, and channels hidden with "Never show".
 */
data class HiddenSet(
    val watchedOrCompleted: Set<String> = emptySet(),
    val thumbsDown: Set<String> = emptySet(),
    val channelIds: Set<String> = emptySet()
) {
    /** Whether the video [videoId] of channel [channelId] is left out under [rule]. */
    fun hides(videoId: String, channelId: String, rule: HideRule): Boolean =
        videoId in thumbsDown || channelId in channelIds || (rule == HideRule.HideAll && videoId in watchedOrCompleted)

    fun hides(video: Video, rule: HideRule): Boolean = hides(video.id, video.channelId, rule)
}
