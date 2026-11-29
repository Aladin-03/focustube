package dev.aladins.focustube.core.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons

/**
 * Mark complete on video rows, the twin of [WatchLaterButton]: an outlined check circle (not
 * completed) or a filled pine one (completed). Tapping toggles it.
 */
@Composable
fun MarkCompleteButton(isCompleted: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            painter = painterResource(
                if (isCompleted) FocusTubeIcons.CheckCircleFilled else FocusTubeIcons.CheckCircle
            ),
            contentDescription = stringResource(
                if (isCompleted) R.string.action_undo_complete else R.string.action_mark_complete
            ),
            tint = if (isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
