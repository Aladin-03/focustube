package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/** Bar heights from DESIGN.md (4 dp wide, rising). */
private val BarHeights = listOf(7.dp, 10.dp, 13.dp)
private val BarWidth = 4.dp
private val BarShape = RoundedCornerShape(1.dp)

/**
 * Three small rising bars and the level word: [filled] bars (1 beginner, 2 intermediate,
 * 3 advanced) in pine, the rest in meterOff. TalkBack reads only [label].
 */
@Composable
fun LevelMeter(filled: Int, label: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.clearAndSetSemantics { contentDescription = label }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            BarHeights.forEachIndexed { i, height ->
                Box(
                    Modifier.size(width = BarWidth, height = height).background(
                        if (i < filled) MaterialTheme.colorScheme.primary else FocusTubeTheme.colors.meterOff,
                        BarShape
                    )
                )
            }
        }
        Box(Modifier.width(FocusTubeTheme.spacing.xs + 2.dp))
        Text(
            text = label,
            style = FocusTubeTheme.typography.label,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@PreviewLightDark
@Composable
private fun LevelMeterPreview() {
    FocusTubeTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LevelMeter(1, "Beginner")
            LevelMeter(2, "Intermediate")
            LevelMeter(3, "Advanced")
        }
    }
}
