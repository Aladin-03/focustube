package dev.aladins.focustube.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyCheck

/**
 * The last check of [key]: "Key works" / "Checking…" / what went wrong / "Not tested yet" (also
 * when offline). Read out by TalkBack when it changes. Used by Settings and the keys welcome.
 */
@Composable
fun KeyStatusText(key: ApiKey, check: KeyCheck, modifier: Modifier = Modifier) {
    val text =
        when (check) {
            KeyCheck.NotTested -> stringResource(R.string.key_not_tested)

            KeyCheck.Checking -> stringResource(R.string.key_checking)

            KeyCheck.Works -> stringResource(R.string.key_works)

            is KeyCheck.Failed -> when (check.error) {
                AppError.Network -> stringResource(R.string.key_not_tested_offline)
                AppError.YouTubeKeyRejected, AppError.OpenAiKeyRejected -> stringResource(keyTexts(key).failed)
                else -> errorText(check.error).line
            }
        }
    Text(
        text = text,
        style = FocusTubeTheme.typography.meta,
        color = if (check is KeyCheck.Works) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}
