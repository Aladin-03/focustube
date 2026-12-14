package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * Why a pick fits: an optional level meter ([level], e.g. a [LevelMeter]) above the one-line
 * [reason]. No box of its own: it sits straight on the video's [VideoCard], so the card stays the
 * only container. v1.1: [note] is a small muted meta line under the reason ("Ranked by title" on a
 * video that was not judged by its content); no icon, no colour.
 */
@Composable
fun ReasonBox(
    reason: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    level: (@Composable () -> Unit)? = null
) {
    val spacing = FocusTubeTheme.spacing
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        level?.invoke()
        Text(text = reason, style = FocusTubeTheme.typography.body, color = MaterialTheme.colorScheme.onSurface)
        note?.let {
            Text(text = it, style = FocusTubeTheme.typography.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@PreviewLightDark
@Composable
private fun ReasonBoxPreview() {
    FocusTubeTheme {
        ReasonBox("Short, slow lesson on the thumb pattern you asked about.") {
            LevelMeter(filled = 1, label = "Beginner")
        }
    }
}
