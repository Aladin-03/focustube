package dev.aladins.focustube.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.Tag
import dev.aladins.focustube.core.designsystem.components.TagStyle
import dev.aladins.focustube.core.designsystem.components.VideoRow
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.usecase.LibraryMarks
import kotlin.time.Instant

/**
 * A video in a list (search results, the Channels feed, a channel's uploads): meta line, "Short"
 * and "Completed" tags, a thin progress bar if started, and the Watch later bookmark. With
 * [onToggleComplete] the Mark complete check sits under the bookmark (both 44 dp, so the row keeps
 * its height). A scored video shows its [level] with a LevelMeter.
 */
@Composable
fun VideoListItem(
    video: Video,
    marks: LibraryMarks,
    now: Instant,
    onOpen: () -> Unit,
    onToggleWatchLater: () -> Unit,
    modifier: Modifier = Modifier,
    showShortTag: Boolean = true,
    onToggleComplete: (() -> Unit)? = null,
    level: Level? = null
) {
    val isCompleted = video.id in marks.completedIds
    VideoRow(
        title = video.title,
        meta = videoMetaText(video, now),
        thumbnailUrl = video.thumbnailUrl,
        durationSeconds = video.durationSeconds,
        onClick = onOpen,
        progress = marks.progress[video.id]?.fraction?.takeIf { it > 0f },
        modifier = modifier,
        tags = {
            if (level != null) VideoLevelMeter(level)
            if (showShortTag && video.isShort) Tag(text = stringResource(R.string.tag_short), style = TagStyle.Short)
            if (isCompleted) Tag(text = stringResource(R.string.tag_completed), style = TagStyle.Completed)
        },
        trailing = {
            val isSaved = video.id in marks.savedIds
            if (onToggleComplete == null) {
                WatchLaterButton(isSaved = isSaved, onToggle = onToggleWatchLater)
            } else {
                val size = FocusTubeTheme.spacing.compactTouchTarget
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides size) {
                    Column {
                        WatchLaterButton(
                            isSaved = isSaved,
                            onToggle = onToggleWatchLater,
                            modifier = Modifier.size(size)
                        )
                        MarkCompleteButton(
                            isCompleted = isCompleted,
                            onToggle = onToggleComplete,
                            modifier = Modifier.size(size)
                        )
                    }
                }
            }
        }
    )
}
