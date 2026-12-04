package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * The meta line under a video title: "[channel] · [details]" ("84K views · 3 days ago").
 *
 * When the channel name fits on one line, the whole line reads as before and wraps after at most
 * [maxLines]. When it doesn't (very large text, or a very long name), the channel name gets a line
 * of its own cut with "…" and the details go on the next line, so a name never breaks mid-word.
 */
@Composable
fun MetaText(channel: String?, details: String, modifier: Modifier = Modifier, maxLines: Int = 2) {
    val style = FocusTubeTheme.typography.meta
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val channelFits = remember(channel, style, width) {
            channel.isNullOrBlank() ||
                width == Constraints.Infinity ||
                measurer.measure(channel, style, softWrap = false, maxLines = 1).size.width <= width
        }
        if (channelFits) {
            Text(
                text = listOfNotNull(channel?.takeIf { it.isNotBlank() }, details.takeIf { it.isNotBlank() })
                    .joinToString(META_SEPARATOR),
                style = style,
                color = color,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Column {
                Text(
                    text = channel.orEmpty(),
                    style = style,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (details.isNotBlank()) {
                    Text(text = details, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Separator between parts of meta and status lines. */
const val META_SEPARATOR = " · "
