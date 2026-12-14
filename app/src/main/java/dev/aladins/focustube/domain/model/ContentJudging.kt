package dev.aladins.focustube.domain.model

/** What videos are judged against (ARCHITECTURE "Content judging"). */
sealed interface JudgeContext {
    /** For you: the persona's goal. */
    data class ForYou(val goal: String) : JudgeContext

    /** One roadmap stage: the topic, the stage (its name is its level) and its "what you'll learn" line. */
    data class Stage(val topic: String, val stage: PlannedStage) : JudgeContext

    /** AI search: what was typed, and the goal (if any) for level and angle. */
    data class Search(val query: String, val goal: String?) : JudgeContext
}

/** One video as sent to the judge: its candidate line plus its trimmed [text] and where that came from. */
data class JudgeInput(val candidate: Candidate, val source: CaptionSource, val text: String)

/**
 * OpenAI's verdict on one video's content: [fit] 0-100 with the context, [delivers] 0-100 whether
 * it delivers what its title promises, the [level] it suits, a [reason] written from the content and
 * the [languages] spoken (sorted codes).
 */
data class ContentVerdict(
    val videoId: String,
    val fit: Int,
    val delivers: Int,
    val level: Level?,
    val reason: String,
    val languages: List<String>
) {
    /** [fit], capped at [CLICKBAIT_CAP] when the video doesn't deliver what its title promises. */
    val score: Int get() = if (delivers < DELIVERS_MIN) minOf(fit, CLICKBAIT_CAP) else fit

    /** Shown at all: videos scoring under [MIN_SCORE] are dropped. */
    val passes: Boolean get() = score >= MIN_SCORE

    companion object {
        /** Below this [delivers] the title promises more than the video gives (clickbait). */
        const val DELIVERS_MIN = 40

        /** The highest score a clickbait video can have. */
        const val CLICKBAIT_CAP = 30

        /** Videos under this score are left out. */
        const val MIN_SCORE = 40
    }
}
