package dev.aladins.focustube.core.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.Tag
import dev.aladins.focustube.core.designsystem.components.TagStyle
import dev.aladins.focustube.core.designsystem.components.VideoRow
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.usecase.LibraryMarks
import kotlin.time.Instant

/**
 * A video in a list (search results, the Channels feed, a channel's uploads): meta line, "Short"
 * and "Completed" tags, a thin progress bar if started, and the Watch later bookmark. With
 * [onToggleComplete] the Mark complete check sits under the bookmark (both drawn at 44 dp with a
 * 48 dp touch area, so the row keeps its height). A scored video shows its [level] with a LevelMeter. Roadmap rows add the "Watched"
 * and "New voice" tags, a [below] slot (the reason) and ⋯ ([onMore]) beside it, inside the row's card; AI search rows
 * add "Your channel" ([isYourChannel]) and "New voice". v1.1: [languageTag] ("HI+EN") shows when 2+
 * content languages are chosen.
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
    level: Level? = null,
    showWatchedTag: Boolean = false,
    isNewVoice: Boolean = false,
    isYourChannel: Boolean = false,
    languageTag: String? = null,
    below: (@Composable () -> Unit)? = null,
    onMore: (() -> Unit)? = null
) {
    val isCompleted = video.id in marks.completedIds
    val isWatched = marks.progress[video.id]?.isWatched == true
    VideoRow(
        title = video.title,
        channel = video.channelTitle,
        meta = videoMetaDetails(video, now),
        thumbnailUrl = video.thumbnailUrl,
        durationSeconds = video.durationSeconds,
        onClick = onOpen,
        progress = marks.progress[video.id]?.fraction?.takeIf { it > 0f },
        tags = {
            if (level != null) VideoLevelMeter(level)
            if (isYourChannel) VideoTag(R.string.tag_your_channel, TagStyle.YourChannel)
            if (isNewVoice) VideoTag(R.string.tag_new_voice, TagStyle.NewVoice)
            if (showWatchedTag && isWatched) VideoTag(R.string.tag_watched, TagStyle.Watched)
            if (showShortTag && video.isShort) VideoTag(R.string.tag_short, TagStyle.Short)
            if (isCompleted) VideoTag(R.string.tag_completed, TagStyle.Completed)
            if (languageTag != null) LanguageTag(languageTag)
        },
        trailing = {
            RowButtons(video.id in marks.savedIds, isCompleted, onToggleWatchLater, onToggleComplete)
        },
        modifier = modifier,
        below = if (below != null || onMore != null) ({ BelowRow(below, onMore) }) else null
    )
}

@Composable
private fun VideoTag(@StringRes text: Int, style: TagStyle) = Tag(text = stringResource(text), style = style)

/** A video's language tag ("HI+EN"), read out as "Language: HI+EN". */
@Composable
fun LanguageTag(label: String) {
    val description = stringResource(R.string.language_tag_description, label)
    Tag(text = label, style = TagStyle.Language, modifier = Modifier.semantics { contentDescription = description })
}

/** The Watch later bookmark, with the Mark complete check under it when [onToggleComplete] is set. */
@Composable
private fun RowButtons(
    isSaved: Boolean,
    isCompleted: Boolean,
    onToggleWatchLater: () -> Unit,
    onToggleComplete: (() -> Unit)?
) {
    if (onToggleComplete == null) {
        WatchLaterButton(isSaved = isSaved, onToggle = onToggleWatchLater)
        return
    }
    val size = FocusTubeTheme.spacing.compactTouchTarget
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides size) {
        Column {
            WatchLaterButton(isSaved = isSaved, onToggle = onToggleWatchLater, modifier = Modifier.size(size))
            MarkCompleteButton(isCompleted = isCompleted, onToggle = onToggleComplete, modifier = Modifier.size(size))
        }
    }
}

/** Under the row, inside the same card: the [below] slot (the reason) and ⋯. */
@Composable
private fun BelowRow(below: (@Composable () -> Unit)?, onMore: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { below?.invoke() }
        if (onMore != null) {
            IconButton(onClick = onMore) {
                Icon(
                    painterResource(FocusTubeIcons.More),
                    contentDescription = stringResource(R.string.action_more_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
