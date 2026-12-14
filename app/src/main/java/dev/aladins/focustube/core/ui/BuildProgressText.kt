package dev.aladins.focustube.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.BuildProgress
import dev.aladins.focustube.core.designsystem.components.BuildStepRow
import dev.aladins.focustube.core.designsystem.components.BuildStepState
import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.BuildStep

/**
 * A build's [BuildProgress] drawn with the shared design-system card: the labels and counts of
 * DESIGN `BuildProgress`. One place for every screen (For you, Show more, Roadmap, AI search).
 */
@Composable
fun BuildProgressCard(progress: BuildProgress, modifier: Modifier = Modifier) {
    val currentIndex = progress.steps.indexOf(progress.current)
    val rows =
        progress.steps.mapIndexed { i, step ->
            val state =
                when {
                    i < currentIndex -> BuildStepState.Done
                    i == currentIndex -> BuildStepState.Current
                    else -> BuildStepState.Later
                }
            val current = state == BuildStepState.Current
            val paused = step == BuildStep.ReadingCaptions && progress.captionsPaused
            BuildStepRow(
                label = stringResource(if (paused) R.string.progress_captions_paused else step.label()),
                state = state,
                count = if (current && progress.total > 0 &&
                    !paused
                ) {
                    countText(step, progress.done, progress.total)
                } else {
                    null
                },
                fraction =
                    if (current && step == BuildStep.ReadingCaptions && progress.total > 0 && !paused) {
                        progress.done.toFloat() / progress.total
                    } else {
                        null
                    },
                paused = paused
            )
        }
    val paused = progress.current == BuildStep.ReadingCaptions && progress.captionsPaused
    BuildProgress(
        steps = rows,
        announcement = stringResource(if (paused) R.string.progress_captions_paused else progress.current.label()),
        modifier = modifier
    )
}

/** The status line text while a build runs: "Reading the videos…" once reading starts, else [before]. */
@Composable
fun buildStatusText(progress: BuildProgress, before: String): String =
    if (progress.current == BuildStep.ReadingCaptions || progress.current == BuildStep.JudgingContent) {
        stringResource(R.string.status_reading_videos)
    } else {
        before
    }

@Composable
private fun countText(step: BuildStep, done: Int, total: Int): String = when (step) {
    BuildStep.JudgingContent -> pluralStringResource(R.plurals.progress_count_groups, total, done, total)
    else -> stringResource(R.string.progress_count, done, total)
}

private fun BuildStep.label(): Int = when (this) {
    BuildStep.WritingSearches -> R.string.progress_writing_searches
    BuildStep.PlanningStages -> R.string.progress_planning_stages
    BuildStep.SearchingYouTube -> R.string.progress_searching_youtube
    BuildStep.CheckingChannels -> R.string.progress_checking_channels
    BuildStep.ChoosingByTitle -> R.string.progress_choosing_by_title
    BuildStep.ReadingCaptions -> R.string.progress_reading_captions
    BuildStep.JudgingContent -> R.string.progress_judging_content
}
