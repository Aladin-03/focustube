package dev.aladins.focustube.feature.personas.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.ChannelAvatar
import dev.aladins.focustube.core.designsystem.components.FtTextButton
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.HiddenChannel

/** A hidden channel on the edit persona screen (03): avatar, name and Unhide. */
@Composable
fun HiddenChannelRow(channel: HiddenChannel, onUnhide: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = FocusTubeTheme.spacing
    val name = channel.title ?: stringResource(R.string.hidden_channel_unknown)
    val unhideLabel = stringResource(R.string.action_unhide_channel, name)
    Row(
        modifier = modifier.fillMaxWidth().heightIn(
            min = spacing.touchTarget
        ).padding(start = spacing.lg, end = spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChannelAvatar(name = name, imageUrl = channel.avatarUrl, size = FocusTubeTheme.spacing.xxxl)
        Spacer(Modifier.width(spacing.md))
        Text(
            text = name,
            style = FocusTubeTheme.typography.body,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        FtTextButton(
            text = stringResource(R.string.action_unhide),
            onClick = onUnhide,
            modifier = Modifier.semantics { contentDescription = unhideLabel }
        )
    }
}
