package dev.aladins.focustube.feature.personas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.FtTopBar
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.core.designsystem.components.PrimaryButton
import dev.aladins.focustube.core.designsystem.components.SecondaryButton
import dev.aladins.focustube.core.designsystem.components.SettingsDivider
import dev.aladins.focustube.core.designsystem.components.SettingsGroup
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.PersonaFormFields
import dev.aladins.focustube.domain.model.HiddenChannel
import dev.aladins.focustube.feature.personas.components.HiddenChannelRow

/**
 * Create / edit persona (03): name, goal, Save; in edit mode also Archive persona with its note.
 * Edit mode also lists the persona's hidden channels ("Never show") with Unhide and Undo; the
 * section is hidden when empty. Stateless.
 */
@Composable
fun EditPersonaScreen(
    state: EditPersonaUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onGoalChange: (String) -> Unit,
    onSave: () -> Unit,
    onArchive: () -> Unit,
    modifier: Modifier = Modifier,
    hiddenActions: HiddenChannelActions = HiddenChannelActions()
) {
    val spacing = FocusTubeTheme.spacing
    val snackbar = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)
    val unhiddenText = state.unhideUndo?.let {
        stringResource(
            R.string.channel_unhidden,
            it.title ?: stringResource(R.string.hidden_channel_unknown)
        )
    }
    LaunchedEffect(state.unhideUndo) {
        state.unhideUndo ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(
            unhiddenText.orEmpty(),
            actionLabel = undoLabel,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) hiddenActions.onUndoUnhide() else hiddenActions.onUndoDismissed()
    }
    Box(modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
            FtTopBar(
                title = stringResource(
                    if (state.isNew) R.string.edit_persona_title_new else R.string.edit_persona_title_edit
                ),
                onBack = onBack
            )
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                return@Column
            }
            Column(
                modifier =
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.screenHorizontal, vertical = spacing.sm)
            ) {
                PersonaFormFields(
                    name = state.name,
                    goal = state.goal,
                    nameError = state.nameError,
                    goalError = state.goalError,
                    onNameChange = onNameChange,
                    onGoalChange = onGoalChange
                )
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(
                    text = stringResource(if (state.isNew) R.string.action_create_persona else R.string.action_save),
                    onClick = onSave,
                    enabled = state.canSave,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.hiddenChannels.isNotEmpty()) {
                    Spacer(Modifier.height(spacing.xxl))
                    SettingsGroup(label = stringResource(R.string.hidden_channels_title)) {
                        state.hiddenChannels.forEachIndexed { i, channel ->
                            if (i > 0) SettingsDivider()
                            HiddenChannelRow(channel = channel, onUnhide = { hiddenActions.onUnhide(channel) })
                        }
                    }
                }
                if (!state.isNew) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(vertical = spacing.xxl)
                    )
                    SecondaryButton(
                        text = stringResource(R.string.action_archive_persona),
                        onClick = onArchive,
                        enabled = state.canArchive,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(spacing.md))
                    InfoBox(
                        text =
                            stringResource(
                                if (state.canArchive) R.string.archive_persona_note else R.string.archive_persona_last
                            )
                    )
                }
                Spacer(Modifier.height(spacing.xxl))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/** The hidden channels section's callbacks. */
data class HiddenChannelActions(
    val onUnhide: (HiddenChannel) -> Unit = {},
    val onUndoUnhide: () -> Unit = {},
    val onUndoDismissed: () -> Unit = {}
)

@PreviewLightDark
@Composable
private fun EditPersonaScreenPreview() {
    FocusTubeTheme {
        EditPersonaScreen(
            state =
                EditPersonaUiState(
                    isNew = false,
                    isLoading = false,
                    name = "Guitar",
                    goal = "Learn fingerstyle guitar. I'm a beginner.",
                    canArchive = true
                ),
            onBack = {},
            onNameChange = {},
            onGoalChange = {},
            onSave = {},
            onArchive = {}
        )
    }
}
