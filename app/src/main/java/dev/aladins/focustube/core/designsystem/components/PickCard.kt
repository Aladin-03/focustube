package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * One pick (screen 05): large 16:9 thumbnail, title with [tags] ("New voice", "Short"), [meta]
 * ("Marty Music · 40K views · 3 days ago"), the [reason] box, and the [actions] row (thumbs up and
 * down, Later, ⋯). Tapping the thumbnail or title opens the video ([onClick]).
 */
@Composable
fun PickCard(
    title: String,
    meta: String,
    thumbnailUrl: String?,
    durationSeconds: Long,
    onClick: () -> Unit,
    reason: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    tags: (@Composable () -> Unit)? = null
) {
    val spacing = FocusTubeTheme.spacing
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Column(Modifier.clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Thumbnail(
                url = thumbnailUrl,
                durationSeconds = durationSeconds,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            )
            Text(
                text = title,
                style = FocusTubeTheme.typography.videoTitle,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            if (tags != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) { tags() }
            }
            Text(
                text = meta,
                style = FocusTubeTheme.typography.meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        reason()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@PreviewLightDark
@Composable
private fun PickCardPreview() {
    FocusTubeTheme {
        PickCard(
            title = "Travis picking in 10 minutes",
            meta = "Fingerstyle Fred · 84K views · 3 days ago",
            thumbnailUrl = null,
            durationSeconds = 664,
            onClick = {},
            reason = { ReasonBox("The thumb pattern you asked about, slowly.") { LevelMeter(1, "Beginner") } },
            actions = {
                ThumbButton(FocusTubeIcons.ThumbUp, FocusTubeIcons.ThumbUpFilled, "Helpful", true, onClick = {})
                ThumbButton(FocusTubeIcons.ThumbDown, FocusTubeIcons.ThumbDownFilled, "Not for me", false, onClick = {})
            },
            tags = { Tag("New voice", TagStyle.NewVoice) }
        )
    }
}
