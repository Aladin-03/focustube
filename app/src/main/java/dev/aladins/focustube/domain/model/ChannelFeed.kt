package dev.aladins.focustube.domain.model

/**
 * The sections of the Channels feed (REQUIREMENTS.md, My channels). [key] is what is stored to
 * remember a collapsed section, so it never changes.
 */
enum class FeedSection(val key: String) {
    /** Goal-less (or no OpenAI key): published 0-7 days ago. */
    ThisWeek("week"),

    /** 8-30 days ago. */
    ThisMonth("month"),

    /** 31-182 days ago. Nothing older is in the feed; the channel page has it. */
    LastSixMonths("six_months"),

    /** Goal persona: relevant uploads from the last 30 days. */
    New("new"),

    /** Goal persona: the channels' videos of any age, ranked by fit with the goal. */
    BestForGoal("best");

    companion object {
        fun fromKey(key: String): FeedSection? = entries.firstOrNull { it.key == key }
    }
}

/** A video in the feed, with its relevance to the persona's goal when it has been scored. */
data class FeedVideo(val video: Video, val relevance: Relevance? = null)

/**
 * One non-empty section. A collapsed section keeps its header but shows no videos. [hasMore]: more
 * videos than shown ("Show more", Best for your goal only).
 */
data class FeedSectionContent(
    val section: FeedSection,
    val videos: List<FeedVideo>,
    val isCollapsed: Boolean,
    val hasMore: Boolean = false
)

/** How the feed is laid out. */
enum class FeedMode {
    /** Persona without a goal: This week / This month / Last 6 months. */
    Dated,

    /** Persona with a goal but no OpenAI key: the date sections plus a note to add the key. */
    DatedNoKey,

    /** Persona with a goal and a key: New, then Best for your goal. */
    Goal
}

/** The Channels feed of a persona, ready to show. Empty sections are left out. */
data class ChannelFeed(val mode: FeedMode = FeedMode.Dated, val sections: List<FeedSectionContent> = emptyList()) {
    val isEmpty: Boolean get() = sections.isEmpty()
}
