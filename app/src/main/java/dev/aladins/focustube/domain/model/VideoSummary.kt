package dev.aladins.focustube.domain.model

/** What a summary was written from (the sheet's source line). */
enum class SummarySource {
    /** The video's captions. */
    Captions,

    /** Its description and chapters, when there were no captions (or YouTube paused them). */
    Description
}

/** A Summarize result (sheet 25): 4 to 6 points in English, who it's for, and what it was written from. */
data class VideoSummary(val videoId: String, val points: List<String>, val level: Level?, val source: SummarySource)

/** Where a Summarize run is, for the sheet's progress line. */
enum class SummaryStep {
    /** Getting the saved captions, or downloading them. */
    ReadingVideo,

    /** YouTube paused captions: the summary is written from the description. */
    CaptionsPaused,

    /** The OpenAI call. */
    Writing
}
