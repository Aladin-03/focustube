package dev.aladins.focustube.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.FtTextField
import dev.aladins.focustube.core.designsystem.components.PrimaryButton

/**
 * Masked paste field with "Save and test", for either key (Settings sheet and keys welcome). What
 * is pasted lives only in this field's memory (never in saved state) until Save hands it on; the
 * field is then cleared.
 */
@Composable
fun KeyField(hasKey: Boolean, onSave: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var typed by remember { mutableStateOf("") }
    Column(modifier) {
        FtTextField(
            value = typed,
            onValueChange = { typed = it },
            label = stringResource(R.string.key_field),
            placeholder = stringResource(if (hasKey) R.string.key_replace_hint else R.string.key_hint),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            visualTransformation = PasswordVisualTransformation()
        )
        PrimaryButton(
            text = stringResource(R.string.key_save),
            onClick = {
                onSave(typed)
                typed = ""
            },
            enabled = enabled && typed.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
