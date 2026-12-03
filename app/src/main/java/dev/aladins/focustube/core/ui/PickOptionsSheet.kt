package dev.aladins.focustube.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.OptionsSheet
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/** What the pick options sheet acts on, and its callbacks. Each action closes the sheet. */
data class PickOptions(
    val videoTitle: String,
    val channelTitle: String,
    val isInWatchLater: Boolean,
    /** The persona follows the channel: "In My channels" instead of "Add … to My channels". */
    val isFollowed: Boolean,
    val onToggleWatchLater: () -> Unit,
    val onNotForMyGoal: () -> Unit,
    val onNeverShowChannel: () -> Unit,
    val onAddChannel: () -> Unit,
    /** "Not for my goal" (a thumbs down) is offered only in personas with a goal (AI search). */
    val showNotForMyGoal: Boolean = true
)

/**
 * Pick options (screen 07), opened from ⋯ on a pick, a roadmap row or an AI search result: Save to Watch
 * later, Not for my goal (same as thumbs down), Never show [channel], Add [channel] to My channels.
 */
@Composable
fun PickOptionsSheet(options: PickOptions, onDismiss: () -> Unit) {
    val spacing = FocusTubeTheme.spacing
    fun act(action: () -> Unit): () -> Unit = {
        action()
        onDismiss()
    }
    OptionsSheet(onDismiss = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = spacing.lg)) {
            Text(
                text = options.videoTitle,
                style = FocusTubeTheme.typography.videoTitle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = spacing.xl).padding(bottom = spacing.sm).semantics {
                    heading()
                }
            )
            OptionRow(
                icon = if (options.isInWatchLater) FocusTubeIcons.BookmarkFilled else FocusTubeIcons.Library,
                text = stringResource(
                    if (options.isInWatchLater) R.string.action_remove_watch_later else R.string.action_save_watch_later
                ),
                onClick = act(options.onToggleWatchLater)
            )
            if (options.showNotForMyGoal) {
                OptionRow(
                    FocusTubeIcons.ThumbDown,
                    stringResource(R.string.pick_not_for_my_goal),
                    act(options.onNotForMyGoal)
                )
            }
            OptionRow(
                FocusTubeIcons.Block,
                stringResource(R.string.pick_never_show_channel, options.channelTitle),
                act(options.onNeverShowChannel)
            )
            if (options.isFollowed) {
                OptionRow(FocusTubeIcons.Channels, stringResource(R.string.pick_in_my_channels), onClick = null)
            } else {
                OptionRow(
                    FocusTubeIcons.Add,
                    stringResource(R.string.pick_add_channel, options.channelTitle),
                    act(options.onAddChannel)
                )
            }
        }
    }
}

/** One sheet row: icon and text; [onClick] null shows it as a quiet, disabled line. */
@Composable
private fun OptionRow(@DrawableRes icon: Int, text: String, onClick: (() -> Unit)?) {
    val spacing = FocusTubeTheme.spacing
    val color = if (onClick != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .heightIn(min = FocusTubeTheme.spacing.touchTarget)
                .padding(horizontal = spacing.xl),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = color)
        Spacer(Modifier.width(spacing.lg))
        Text(text = text, style = FocusTubeTheme.typography.body, color = color)
    }
}
