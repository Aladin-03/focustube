package dev.aladins.focustube.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.components.EmptyState
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.domain.model.ApiKey

/** The key an error asks the user to fix in Settings (missing or refused), or null. */
fun AppError.keyToFix(): ApiKey? = when (this) {
    AppError.NoYouTubeKey, AppError.YouTubeKeyRejected -> ApiKey.YouTube
    AppError.NoOpenAiKey, AppError.OpenAiKeyRejected -> ApiKey.OpenAi
    else -> null
}

/**
 * One-line [error] in an InfoBox. A key error ("YouTube didn't accept your key. Check it in
 * Settings.") offers Open Settings at that key and never a retry (nothing retries a refused key);
 * any other error offers [retryLabel] if given.
 */
@Composable
fun ErrorInfoBox(
    error: AppError,
    onAddKey: (ApiKey) -> Unit,
    modifier: Modifier = Modifier,
    retryLabel: String? = null,
    onRetry: () -> Unit = {}
) {
    val text = errorText(error)
    val key = error.keyToFix()
    InfoBox(
        text = text.line,
        icon = text.icon,
        actionLabel = if (key != null) stringResource(R.string.action_open_settings) else retryLabel,
        onAction = if (key != null) ({ onAddKey(key) }) else onRetry,
        modifier = modifier
    )
}

/** [error] as a centred [EmptyState], with the same actions as [ErrorInfoBox]. */
@Composable
fun ErrorEmptyState(
    error: AppError,
    onAddKey: (ApiKey) -> Unit,
    modifier: Modifier = Modifier,
    retryLabel: String? = null,
    onRetry: () -> Unit = {}
) {
    val text = errorText(error)
    val key = error.keyToFix()
    EmptyState(
        title = text.title,
        message = text.message,
        icon = text.icon,
        actionLabel = if (key != null) stringResource(R.string.action_open_settings) else retryLabel,
        onAction = if (key != null) ({ onAddKey(key) }) else onRetry,
        modifier = modifier
    )
}
