package dev.aladins.focustube.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.FtTextButton
import dev.aladins.focustube.core.designsystem.components.OptionsSheet
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.ApiKey

/** Sheet to paste [key]: what it's for, the masked [KeyField], "How to get it" and (if saved) "Remove key". */
@Composable
fun KeySheet(
    key: ApiKey,
    hasKey: Boolean,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    onHowToGet: () -> Unit,
    onDismiss: () -> Unit
) {
    val spacing = FocusTubeTheme.spacing
    val texts = keyTexts(key)
    OptionsSheet(onDismiss = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = spacing.xl).padding(bottom = spacing.lg)) {
            Text(
                text = stringResource(texts.name),
                style = FocusTubeTheme.typography.section,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(spacing.sm))
            Text(
                text = stringResource(texts.explainer),
                style = FocusTubeTheme.typography.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(spacing.lg))
            KeyField(hasKey = hasKey, onSave = onSave)
            FlowRow(Modifier.padding(top = spacing.sm), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                FtTextButton(text = stringResource(R.string.key_how_to_get), onClick = onHowToGet)
                if (hasKey) FtTextButton(text = stringResource(R.string.key_remove), onClick = onRemove)
            }
        }
    }
}
