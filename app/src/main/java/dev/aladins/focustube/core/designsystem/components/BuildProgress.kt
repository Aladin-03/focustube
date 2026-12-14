package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/** Where a step of a [BuildProgress] card is. */
enum class BuildStepState { Done, Current, Later }

/**
 * One step: its [label], an optional live [count] ("8 of 15"), and for the current step an optional
 * determinate [fraction] (a thin bar under it). [paused]: the step runs without its usual work
 * (captions paused), so it gets no spinner.
 */
data class BuildStepRow(
    val label: String,
    val state: BuildStepState,
    val count: String? = null,
    val fraction: Float? = null,
    val paused: Boolean = false
)

/**
 * The v1.1 step-by-step progress of a build (DESIGN `BuildProgress`): a surface card with the steps
 * as a short checklist. Done steps get a pine check, the current one a small spinner and its live
 * count, later ones are muted. Screen readers hear [announcement] (the current step) when it
 * changes, not every count.
 */
@Composable
fun BuildProgress(steps: List<BuildStepRow>, announcement: String, modifier: Modifier = Modifier) {
    val spacing = FocusTubeTheme.spacing
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, FocusTubeTheme.shapes.card)
                .padding(horizontal = spacing.lg, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        Box(
            Modifier.clearAndSetSemantics {
                contentDescription = announcement
                liveRegion = LiveRegionMode.Polite
            }
        )
        steps.forEach { StepRow(it) }
    }
}

@Composable
private fun StepRow(step: BuildStepRow) {
    val spacing = FocusTubeTheme.spacing
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                when {
                    step.state == BuildStepState.Done ->
                        Icon(
                            painter = painterResource(FocusTubeIcons.CheckCircleFilled),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )

                    step.state == BuildStepState.Current && !step.paused ->
                        CircularProgressIndicator(Modifier.size(14.dp), color = colors.primary, strokeWidth = 2.dp)

                    else ->
                        Icon(
                            painter = painterResource(FocusTubeIcons.CheckCircle),
                            contentDescription = null,
                            tint = colors.outline,
                            modifier = Modifier.size(18.dp)
                        )
                }
            }
            Text(
                text = step.label,
                style = FocusTubeTheme.typography.body,
                color = if (step.state == BuildStepState.Later) colors.outline else colors.onSurface,
                modifier = Modifier.padding(start = spacing.sm).weight(1f)
            )
            step.count?.let {
                Text(
                    text = it,
                    style = FocusTubeTheme.typography.mono,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = spacing.sm)
                )
            }
        }
        if (step.state == BuildStepState.Current && step.fraction != null) {
            LinearProgressIndicator(
                progress = { step.fraction },
                modifier = Modifier.fillMaxWidth().padding(start = 28.dp, top = spacing.xs),
                color = colors.primary,
                trackColor = colors.surfaceVariant,
                drawStopIndicator = {}
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun BuildProgressPreview() {
    FocusTubeTheme {
        BuildProgress(
            steps =
                listOf(
                    BuildStepRow("Writing searches", BuildStepState.Done),
                    BuildStepRow("Searching YouTube", BuildStepState.Done, "4 of 4"),
                    BuildStepRow("Checking channels and numbers", BuildStepState.Done),
                    BuildStepRow("Choosing by title", BuildStepState.Done),
                    BuildStepRow("Reading captions", BuildStepState.Current, "8 of 12", fraction = 8 / 12f),
                    BuildStepRow("Judging the content", BuildStepState.Later)
                ),
            announcement = "Reading captions"
        )
    }
}
