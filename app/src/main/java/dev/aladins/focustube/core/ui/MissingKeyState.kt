package dev.aladins.focustube.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.EmptyState
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.ApiKey

/**
 * Missing key (19): replaces a tab's content when a key it needs isn't there. [missing] comes
 * from `missingKeys` (YouTube first); with both missing, Add key and How to get it go to YouTube
 * first. [onUseClassic] adds "Use Classic search" (AI search when only OpenAI is missing). Nothing
 * saved is touched: the tab's content shows again once the key is added.
 */
@Composable
fun MissingKeyState(
    missing: List<ApiKey>,
    onAddKey: (ApiKey) -> Unit,
    onHowToGet: (ApiKey) -> Unit,
    modifier: Modifier = Modifier,
    onUseClassic: (() -> Unit)? = null
) {
    val first = missing.firstOrNull() ?: return
    val both = missing.size > 1
    val (title, line) =
        when {
            both -> R.string.missing_key_both_title to R.string.missing_key_both_line
            first == ApiKey.YouTube -> R.string.missing_key_youtube_title to R.string.missing_key_youtube_line
            else -> R.string.missing_key_openai_title to R.string.missing_key_openai_line
        }
    EmptyState(
        title = stringResource(title),
        message = stringResource(line),
        icon = FocusTubeIcons.Settings,
        actionLabel = stringResource(R.string.missing_key_add),
        onAction = { onAddKey(first) },
        secondaryLabel = stringResource(R.string.key_how_to_get),
        onSecondary = { onHowToGet(first) },
        linkLabel = onUseClassic?.let { stringResource(R.string.action_use_classic_search) },
        onLink = onUseClassic,
        modifier = modifier
    )
}

@PreviewLightDark
@Composable
private fun MissingKeyStatePreview() {
    FocusTubeTheme {
        Box(Modifier.background(MaterialTheme.colorScheme.background)) {
            MissingKeyState(listOf(ApiKey.OpenAi), {}, {}, onUseClassic = {})
        }
    }
}
