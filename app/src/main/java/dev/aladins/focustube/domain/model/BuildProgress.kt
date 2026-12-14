package dev.aladins.focustube.domain.model

/** A step of a build, in the order builds run them (DESIGN `BuildProgress`). */
enum class BuildStep {
    WritingSearches,
    PlanningStages,
    SearchingYouTube,
    CheckingChannels,
    ChoosingByTitle,
    ReadingCaptions,
    JudgingContent
}

/**
 * Where a For you Refresh, Show more, roadmap build or AI search is (ARCHITECTURE "Progress"): the
 * [steps] it uses in order, the [current] one with [done] of [total] (0 of 0: no count), and whether
 * captions are paused (blocked by YouTube or over the budget), so reading says it uses descriptions.
 */
data class BuildProgress(
    val steps: List<BuildStep>,
    val current: BuildStep,
    val done: Int = 0,
    val total: Int = 0,
    val captionsPaused: Boolean = false
) {
    /** The same run at [step] (no count yet). */
    fun at(step: BuildStep, total: Int = 0): BuildProgress = copy(current = step, done = 0, total = total)

    /** [done] of [total] in the current step. */
    fun count(done: Int, total: Int = this.total): BuildProgress = copy(done = done, total = total)

    companion object {
        val FOR_YOU =
            listOf(
                BuildStep.WritingSearches,
                BuildStep.SearchingYouTube,
                BuildStep.CheckingChannels,
                BuildStep.ChoosingByTitle,
                BuildStep.ReadingCaptions,
                BuildStep.JudgingContent
            )
        val ROADMAP = listOf(BuildStep.PlanningStages) + FOR_YOU.drop(1)
        val SEARCH = FOR_YOU.drop(1)
        val SHOW_MORE = listOf(BuildStep.ReadingCaptions, BuildStep.JudgingContent)
    }
}
