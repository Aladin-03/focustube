package dev.aladins.focustube.feature.player.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.TogglePill
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons

/** The player's Watch later toggle: outlined "Watch later", or pineSoft with a filled bookmark. */
@Composable
fun WatchLaterAction(isSaved: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    TogglePill(
        label = stringResource(R.string.watch_later),
        isOn = isSaved,
        onToggle = onToggle,
        iconOff = FocusTubeIcons.Library,
        iconOn = FocusTubeIcons.BookmarkFilled,
        stateText = stringResource(if (isSaved) R.string.watch_later_saved else R.string.watch_later),
        modifier = modifier
    )
}

/** The player's Mark complete toggle: outlined "Complete", or pineSoft with a filled check. */
@Composable
fun CompleteAction(isCompleted: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    TogglePill(
        label = stringResource(R.string.action_complete),
        isOn = isCompleted,
        onToggle = onToggle,
        iconOff = FocusTubeIcons.CheckCircle,
        iconOn = FocusTubeIcons.CheckCircleFilled,
        stateText = stringResource(if (isCompleted) R.string.tag_completed else R.string.action_mark_complete),
        modifier = modifier
    )
}
