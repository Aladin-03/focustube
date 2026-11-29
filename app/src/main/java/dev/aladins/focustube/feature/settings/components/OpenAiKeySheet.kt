package dev.aladins.focustube.feature.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.FtTextButton
import dev.aladins.focustube.core.designsystem.components.FtTextField
import dev.aladins.focustube.core.designsystem.components.OptionsSheet
import dev.aladins.focustube.core.designsystem.components.PrimaryButton
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * Sheet to type the OpenAI key. The field is masked; what is typed lives only in this sheet's
 * memory (never in saved state) until Save hands it to the encrypted store.
 */
@Composable
fun OpenAiKeySheet(hasKey: Boolean, onSave: (String) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val spacing = FocusTubeTheme.spacing
    var typed by remember { mutableStateOf("") }
    OptionsSheet(onDismiss = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = spacing.xl).padding(bottom = spacing.lg)) {
            Text(
                text = stringResource(R.string.settings_openai_key),
                style = FocusTubeTheme.typography.section,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(spacing.sm))
            Text(
                text = stringResource(R.string.settings_openai_key_explainer),
                style = FocusTubeTheme.typography.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(spacing.lg))
            FtTextField(
                value = typed,
                onValueChange = { typed = it },
                label = stringResource(R.string.settings_openai_key_field),
                placeholder =
                    stringResource(
                        if (hasKey) R.string.settings_openai_key_replace_hint else R.string.settings_openai_key_hint
                    ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                visualTransformation = PasswordVisualTransformation()
            )
            PrimaryButton(
                text = stringResource(R.string.settings_openai_key_save),
                onClick = { onSave(typed) },
                enabled = typed.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            )
            if (hasKey) {
                Row(Modifier.padding(top = spacing.sm)) {
                    FtTextButton(text = stringResource(R.string.settings_openai_key_remove), onClick = onRemove)
                }
            }
        }
    }
}
