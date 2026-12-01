package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * Header of a section that can be collapsed (the Channels feed, roadmap stages): title and a
 * chevron, no counts. Tapping anywhere on it toggles. [stateText] is read out by TalkBack
 * ("Expanded" / "Collapsed"). Roadmap stages also pass a [leading] control (the Done check), a
 * [subtitle] ("what you'll learn") and [isMuted] for a done stage; without them it looks as before.
 */
@Composable
fun CollapsibleSection(
    title: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    stateText: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    isMuted: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = FocusTubeTheme.spacing.touchTarget)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics {
                    heading()
                    stateDescription = stateText
                }
                .padding(horizontal = FocusTubeTheme.spacing.screenHorizontal, vertical = FocusTubeTheme.spacing.xs)
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = FocusTubeTheme.typography.section,
                color = with(MaterialTheme.colorScheme) { if (isMuted) onSurfaceVariant else onBackground }
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = FocusTubeTheme.typography.meta,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            painter = painterResource(if (isExpanded) FocusTubeIcons.ChevronUp else FocusTubeIcons.ChevronDown),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
