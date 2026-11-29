package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * Why a pick fits: a surface2 box with an optional level meter ([level], e.g. a [LevelMeter]) above
 * the one-line [reason].
 */
@Composable
fun ReasonBox(reason: String, modifier: Modifier = Modifier, level: (@Composable () -> Unit)? = null) {
    val spacing = FocusTubeTheme.spacing
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, FocusTubeTheme.shapes.box)
                .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        level?.invoke()
        Text(text = reason, style = FocusTubeTheme.typography.body, color = MaterialTheme.colorScheme.onSurface)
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
