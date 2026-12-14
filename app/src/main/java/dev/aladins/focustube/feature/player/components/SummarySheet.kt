package dev.aladins.focustube.feature.player.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.components.LevelMeter
import dev.aladins.focustube.core.designsystem.components.OptionsSheet
import dev.aladins.focustube.core.designsystem.components.StatusLine
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.ErrorInfoBox
import dev.aladins.focustube.core.ui.MissingKeyState
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.SummarySource
import dev.aladins.focustube.domain.model.SummaryStep
import dev.aladins.focustube.domain.model.VideoSummary
import dev.aladins.focustube.feature.player.SummaryState

/**
 * Summary sheet (25): "Summary", the video title, then while working a status line with a
 * progress indicator ("Reading the video…", or "Captions paused by YouTube, using the
 * description"); when done 4 to 6 points, "For: beginners" and the mono source line. No OpenAI key:
 * the missing-key screen for OpenAI. Other errors: an InfoBox with Try again.
 */
@Composable
fun SummarySheet(
    videoTitle: String,
    state: SummaryState,
    onRetry: () -> Unit,
    onAddKey: (ApiKey) -> Unit,
    onHowToGet: (ApiKey) -> Unit,
    onDismiss: () -> Unit
) {
    val spacing = FocusTubeTheme.spacing
    OptionsSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.xl)
                .padding(bottom = spacing.xl)
        ) {
            Text(
                text = stringResource(R.string.summary_title),
                style = FocusTubeTheme.typography.section,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = videoTitle,
                style = FocusTubeTheme.typography.meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(spacing.lg))
            when (state) {
                is SummaryState.Working -> Working(state)

                is SummaryState.Ready -> Summary(state.summary)

                is SummaryState.Failed ->
                    if (state.error == AppError.NoOpenAiKey) {
                        MissingKeyState(listOf(ApiKey.OpenAi), onAddKey, onHowToGet)
                    } else {
                        ErrorInfoBox(
                            error = state.error,
                            onAddKey = onAddKey,
                            retryLabel = stringResource(R.string.action_try_again),
                            onRetry = onRetry
                        )
                    }
            }
        }
    }
}

@Composable
private fun Working(state: SummaryState.Working) {
    val text =
        when {
            state.captionsPaused -> R.string.summary_captions_paused
            state.step == SummaryStep.Writing -> R.string.summary_writing
            else -> R.string.summary_reading
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(PROGRESS_SIZE)
        )
        Spacer(Modifier.width(FocusTubeTheme.spacing.md))
        StatusLine(text = stringResource(text), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Summary(summary: VideoSummary) {
    val spacing = FocusTubeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        summary.points.forEach { point ->
            Row {
                Text(text = "•", style = FocusTubeTheme.typography.body, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(spacing.sm))
                Text(
                    text = point,
                    style = FocusTubeTheme.typography.body,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
    summary.level?.let { level ->
        Spacer(Modifier.height(spacing.lg))
        val (bars, label) =
            when (level) {
                Level.Beginner -> 1 to R.string.summary_for_beginners
                Level.Intermediate -> 2 to R.string.summary_for_intermediate
                Level.Advanced -> 3 to R.string.summary_for_advanced
            }
        LevelMeter(filled = bars, label = stringResource(label))
    }
    Spacer(Modifier.height(spacing.lg))
    Text(
        text =
            stringResource(
                if (summary.source ==
                    SummarySource.Captions
                ) {
                    R.string.summary_from_captions
                } else {
                    R.string.summary_from_description
                }
            ).uppercase(),
        style = FocusTubeTheme.typography.mono,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** The working indicator's size, next to the status line. */
private val PROGRESS_SIZE = 18.dp
