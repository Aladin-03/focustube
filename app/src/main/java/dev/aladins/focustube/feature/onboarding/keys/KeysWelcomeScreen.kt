package dev.aladins.focustube.feature.onboarding.keys

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.components.FtButtonSize
import dev.aladins.focustube.core.designsystem.components.FtTextButton
import dev.aladins.focustube.core.designsystem.components.LogoMark
import dev.aladins.focustube.core.designsystem.components.PrimaryButton
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.KeyField
import dev.aladins.focustube.core.ui.KeyStatusText
import dev.aladins.focustube.core.ui.keyTexts
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyCheck
import dev.aladins.focustube.domain.model.KeySource
import dev.aladins.focustube.domain.model.KeyState

/**
 * Keys welcome (22): close (X), logo, "Two keys, your own", the intro, a card per key (what it's
 * for, a masked paste field with Save and test, How to get it, its status) and Continue. Close and
 * Continue do the same: users can go in with no keys. Stateless.
 */
@Composable
fun KeysWelcomeScreen(
    state: KeysWelcomeUiState,
    onSaveKey: (ApiKey, String) -> Unit,
    onHowToGet: (ApiKey) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = FocusTubeTheme.spacing
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.xl, vertical = spacing.lg)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LogoMark()
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDone) {
                Icon(
                    painter = painterResource(FocusTubeIcons.Close),
                    contentDescription = stringResource(R.string.keys_welcome_close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(spacing.xl))
        Text(
            text = stringResource(R.string.keys_welcome_title),
            style = FocusTubeTheme.typography.displayTitle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(spacing.sm))
        Text(
            text = stringResource(R.string.keys_welcome_intro),
            style = FocusTubeTheme.typography.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(spacing.xl))
        KeyCard(ApiKey.YouTube, R.string.keys_welcome_youtube_note, state.youTubeKey, onSaveKey, onHowToGet)
        Spacer(Modifier.height(spacing.lg))
        KeyCard(ApiKey.OpenAi, R.string.keys_welcome_openai_note, state.openAiKey, onSaveKey, onHowToGet)
        Spacer(Modifier.height(spacing.xxl).weight(1f))
        PrimaryButton(
            text = stringResource(R.string.keys_welcome_continue),
            onClick = onDone,
            size = FtButtonSize.Large,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** One key: its name, what it's for, the paste field, How to get it, and its status once saved. */
@Composable
private fun KeyCard(
    key: ApiKey,
    @StringRes note: Int,
    state: KeyState,
    onSaveKey: (ApiKey, String) -> Unit,
    onHowToGet: (ApiKey) -> Unit
) {
    val spacing = FocusTubeTheme.spacing
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, FocusTubeTheme.shapes.card)
            .padding(spacing.lg)
    ) {
        Text(
            text = stringResource(keyTexts(key).name),
            style = FocusTubeTheme.typography.section,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(spacing.xs))
        Text(
            text = stringResource(note),
            style = FocusTubeTheme.typography.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(spacing.md))
        KeyField(
            hasKey = state.hasKey,
            onSave = { onSaveKey(key, it) },
            enabled = state.check != KeyCheck.Checking
        )
        if (state.hasKey) {
            Spacer(Modifier.height(spacing.sm))
            KeyStatusText(key, state.check)
        }
        FtTextButton(text = stringResource(R.string.key_how_to_get), onClick = { onHowToGet(key) })
    }
}

@PreviewLightDark
@Composable
private fun KeysWelcomeScreenPreview() {
    FocusTubeTheme {
        KeysWelcomeScreen(
            state =
                KeysWelcomeUiState(
                    youTubeKey = KeyState(KeySource.Saved, KeyCheck.Works),
                    openAiKey = KeyState(KeySource.Saved, KeyCheck.Failed(AppError.OpenAiKeyRejected))
                ),
            onSaveKey = { _, _ -> },
            onHowToGet = {},
            onDone = {}
        )
    }
}
