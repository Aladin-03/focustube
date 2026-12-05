package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * A video in a list, drawn as one [VideoCard]: 136x77 dp thumbnail on the left; title, meta
 * ([channel] · [meta], see [MetaText]) and [tags] on the right, and an optional [trailing] action
 * (e.g. the Watch later bookmark, or the bookmark and Mark complete stacked). [below] (a reason and
 * ⋯) sits inside the same card under the row. Used by search, channels, the roadmap and the
 * library. Cards keep the screen's 16 dp side margins, with 8 dp between them.
 *
 * Tapping the thumbnail and text part ([onClick]) opens the video. The trailing slot never makes
 * the row taller than its thumbnail: a slot taller than the thumbnail is centred on it and reaches
 * into the card's padding. Its 48 dp buttons sit 4 dp from the card's edge, so their icons line up
 * with the card's padding.
 */
@Composable
fun VideoRow(
    title: String,
    channel: String?,
    meta: String,
    thumbnailUrl: String?,
    durationSeconds: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    tags: @Composable () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null
) {
    val spacing = FocusTubeTheme.spacing
    val padding = videoRowCardPadding
    VideoCard(modifier.padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(
                        start = padding,
                        top = padding,
                        end = if (trailing != null) spacing.xs else padding,
                        bottom = if (below != null) spacing.sm else padding
                    )
        ) {
            RowContent(title, channel, meta, thumbnailUrl, durationSeconds, progress, tags, trailing)
        }
        if (below != null) {
            Box(Modifier.padding(start = padding, end = spacing.xs, bottom = spacing.sm)) { below() }
        }
    }
}

@Composable
private fun RowScope.RowContent(
    title: String,
    channel: String?,
    meta: String,
    thumbnailUrl: String?,
    durationSeconds: Long?,
    progress: Float?,
    tags: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)?
) {
    val spacing = FocusTubeTheme.spacing
    Thumbnail(
        url = thumbnailUrl,
        durationSeconds = durationSeconds,
        shape = FocusTubeTheme.shapes.thumbnailRow,
        progress = progress,
        modifier = Modifier.size(width = THUMBNAIL_WIDTH, height = THUMBNAIL_HEIGHT)
    )
    Spacer(Modifier.width(spacing.md))
    Column(Modifier.weight(1f)) {
        Text(
            text = title,
            style = FocusTubeTheme.typography.videoTitleRow,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        MetaText(channel = channel, details = meta)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = Modifier.padding(top = spacing.xs)
        ) { tags() }
    }
    if (trailing != null) {
        Box(
            Modifier.padding(start = spacing.xs).layout { measurable, constraints ->
                val placeable = measurable.measure(
                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
                )
                val height = minOf(placeable.height, THUMBNAIL_HEIGHT.roundToPx())
                layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
            }
        ) { trailing() }
    }
}

private val THUMBNAIL_WIDTH = 136.dp
private val THUMBNAIL_HEIGHT = 77.dp
