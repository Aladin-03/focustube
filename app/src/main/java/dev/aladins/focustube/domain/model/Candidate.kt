package dev.aladins.focustube.domain.model

/**
 * A video gathered for picks (or a roadmap, or AI search), with its channel's numbers. [country] is
 * the channel's own setting (null if unset); [isOwnChannel]: an upload of the persona's channels.
 */
data class Candidate(
    val video: Video,
    val subscriberCount: Long?,
    val country: String?,
    val isOwnChannel: Boolean = false
) {
    /** 500 to 100,000 subscribers (REQUIREMENTS): eligible for "New voice". */
    val isSmallCreator: Boolean get() = subscriberCount != null && subscriberCount in SMALL_CREATOR_SUBSCRIBERS
}

/** Subscriber range of a small creator. */
val SMALL_CREATOR_SUBSCRIBERS = 500L..100_000L
