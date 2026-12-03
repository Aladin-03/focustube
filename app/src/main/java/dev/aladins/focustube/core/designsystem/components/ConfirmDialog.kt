package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * Confirm before something that can't be undone ("Clear history", "Delete [name] for good"): a
 * title, what happens, Cancel and the confirm text button. With [inProgressLabel] set the work has
 * started: the confirm button shows a spinner and that label, both buttons are disabled and the
 * dialog can't be dismissed until the caller closes it. Off by default.
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    inProgressLabel: String? = null
) {
    val busy = inProgressLabel != null
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            if (busy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FocusTubeTheme.spacing.sm),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(FocusTubeTheme.spacing.lg),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp
                    )
                    FtTextButton(text = inProgressLabel, onClick = {}, enabled = false)
                }
            } else {
                FtTextButton(text = confirmLabel, onClick = onConfirm)
            }
        },
        dismissButton = { FtTextButton(text = cancelLabel, onClick = onDismiss, enabled = !busy) },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@PreviewLightDark
@Composable
private fun ConfirmDialogPreview() {
    FocusTubeTheme {
        ConfirmDialog(
            title = "Delete Cooking for good?",
            message = "Its channels, Watch later, History, picks, roadmaps, searches and feedback are removed " +
                "from this phone. This can't be undone.",
            confirmLabel = "Delete for good",
            cancelLabel = "Cancel",
            onConfirm = {},
            onDismiss = {}
        )
    }
}
