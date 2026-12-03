package dev.aladins.focustube.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * An icon-only thumb (up or down) on picks and in the player, 44 dp drawn (48 dp touch area): outlined in muted when not
 * given, filled pine when given (accessibility state "Selected"). [label] is what TalkBack reads
 * ("Helpful", "Not for my goal").
 */
@Composable
fun ThumbButton(
    @DrawableRes icon: Int,
    @DrawableRes iconSelected: Int,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        modifier =
            modifier.size(FocusTubeTheme.spacing.compactTouchTarget).semantics {
                role = Role.Button
                selected = isSelected
            }
    ) {
        Icon(
            painter = painterResource(if (isSelected) iconSelected else icon),
            contentDescription = label,
            tint = if (isSelected) scheme.primary else scheme.onSurfaceVariant
        )
    }
}

@PreviewLightDark
@Composable
private fun ThumbButtonPreview() {
    FocusTubeTheme {
        ThumbButton(FocusTubeIcons.ThumbUp, FocusTubeIcons.ThumbUpFilled, "Helpful", isSelected = true, onClick = {})
    }
}
