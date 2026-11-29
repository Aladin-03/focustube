package dev.aladins.focustube.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * A pill that switches on and off (the player's "Watch later" and "Complete"): outlined with
 * [iconOff] when off, pineSoft with [iconOn] when on. [stateText] is read out by TalkBack
 * ("Saved", "Completed"...).
 */
@Composable
fun TogglePill(
    label: String,
    isOn: Boolean,
    onToggle: () -> Unit,
    @DrawableRes iconOff: Int,
    @DrawableRes iconOn: Int,
    stateText: String,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onToggle,
        shape = FocusTubeTheme.shapes.pill,
        color = if (isOn) scheme.primaryContainer else scheme.surface,
        contentColor = if (isOn) scheme.onPrimaryContainer else scheme.onSurface,
        border = if (isOn) null else BorderStroke(1.dp, scheme.outline),
        modifier =
            modifier.heightIn(min = FocusTubeTheme.spacing.compactTouchTarget).semantics {
                role = Role.Switch
                stateDescription = stateText
            }
    ) {
        Row(
            Modifier.padding(
                horizontal = FocusTubeTheme.spacing.lg
            ).heightIn(min = FocusTubeTheme.spacing.compactTouchTarget),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(if (isOn) iconOn else iconOff),
                contentDescription = null,
                modifier = Modifier.padding(end = FocusTubeTheme.spacing.sm).size(20.dp)
            )
            Text(text = label, style = FocusTubeTheme.typography.button)
        }
    }
}
