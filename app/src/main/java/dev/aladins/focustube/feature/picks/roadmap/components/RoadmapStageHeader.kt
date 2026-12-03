package dev.aladins.focustube.feature.picks.roadmap.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.CollapsibleSection
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.RoadmapStage
import dev.aladins.focustube.domain.model.StageName

/**
 * A stage's header (screen 21): the Done check (outlined circle / filled pine check, 48 dp touch area), the
 * stage name, "what you'll learn" below it, and the chevron. A done stage's title is muted.
 */
@Composable
fun RoadmapStageHeader(stage: RoadmapStage, isExpanded: Boolean, onToggle: () -> Unit, onToggleDone: () -> Unit) {
    val name = stringResource(stage.name.label())
    val doneLabel =
        stringResource(if (stage.isDone) R.string.action_mark_stage_not_done else R.string.action_mark_stage_done, name)
    val doneState = stringResource(if (stage.isDone) R.string.stage_done else R.string.stage_not_done)
    CollapsibleSection(
        title = name,
        isExpanded = isExpanded,
        onToggle = onToggle,
        stateText = stringResource(if (isExpanded) R.string.section_expanded else R.string.section_collapsed),
        subtitle = stage.learnLine,
        isMuted = stage.isDone,
        leading = {
            IconButton(
                onClick = onToggleDone,
                modifier =
                    Modifier.size(FocusTubeTheme.spacing.compactTouchTarget).semantics {
                        role = Role.Checkbox
                        stateDescription = doneState
                    }
            ) {
                Icon(
                    painter = painterResource(
                        if (stage.isDone) FocusTubeIcons.CheckCircleFilled else FocusTubeIcons.CheckCircle
                    ),
                    contentDescription = doneLabel,
                    tint = with(MaterialTheme.colorScheme) { if (stage.isDone) primary else onSurfaceVariant }
                )
            }
        }
    )
}

/** The stage name as shown. */
@StringRes
fun StageName.label(): Int = when (this) {
    StageName.Intro -> R.string.stage_intro
    StageName.Beginner -> R.string.stage_beginner
    StageName.Intermediate -> R.string.stage_intermediate
    StageName.Advanced -> R.string.stage_advanced
    StageName.Pro -> R.string.stage_pro
}
