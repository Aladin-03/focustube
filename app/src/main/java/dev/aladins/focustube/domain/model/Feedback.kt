package dev.aladins.focustube.domain.model

import kotlin.time.Instant

/** A persona's thumb on a video: Up ("Helpful") teaches what to find more of, Down hides it. */
enum class Thumb { Up, Down }

/**
 * What a persona liked and disliked lately (newest first, at most 20 of each), sent to OpenAI so
 * the next Refresh leans toward the likes and away from the dislikes.
 */
data class FeedbackSummary(val liked: List<Video> = emptyList(), val disliked: List<Video> = emptyList()) {
    val isEmpty: Boolean get() = liked.isEmpty() && disliked.isEmpty()
}

/** A channel a persona chose "Never show" for. [title] is null if its saved details are gone. */
data class HiddenChannel(val channelId: String, val title: String?, val avatarUrl: String?, val hiddenAt: Instant)
