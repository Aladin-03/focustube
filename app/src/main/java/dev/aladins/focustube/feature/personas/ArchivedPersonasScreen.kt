package dev.aladins.focustube.feature.personas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.ConfirmDialog
import dev.aladins.focustube.core.designsystem.components.EmptyState
import dev.aladins.focustube.core.designsystem.components.FtTextButton
import dev.aladins.focustube.core.designsystem.components.FtTopBar
import dev.aladins.focustube.core.designsystem.components.SecondaryButton
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.errorText
import dev.aladins.focustube.domain.model.Persona
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.feature.personas.components.PersonaCard
import kotlin.time.Instant
import kotlinx.coroutines.launch

/** Everything the Archived personas screen can ask for. */
data class ArchivedPersonasActions(
    val onBack: () -> Unit,
    val onRestore: (Long) -> Unit,
    val onDelete: (Long) -> Unit = {},
    val onDeleteCancel: () -> Unit = {},
    val onDeleteConfirm: () -> Unit = {},
    val onDeletedShown: () -> Unit = {},
    val onErrorShown: () -> Unit = {}
)

/**
 * Archived personas (04): each with a muted Delete and Restore; an empty state when there are none.
 * Delete opens the confirm dialog ("Deleting…" while it waits); after it, the "[name] deleted"
 * snackbar (no Undo). Stateless.
 */
@Composable
fun ArchivedPersonasScreen(
    state: ArchivedPersonasUiState,
    actions: ArchivedPersonasActions,
    modifier: Modifier = Modifier
) {
    val spacing = FocusTubeTheme.spacing
    val snackbar = remember { SnackbarHostState() }
    // In the screen's scope: marking the event shown changes the effect's key, which would cancel it.
    val scope = rememberCoroutineScope()
    val deletedText = state.deletedName?.let { stringResource(R.string.persona_deleted, it) }
    LaunchedEffect(state.deletedName) {
        if (deletedText == null) return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(deletedText) }
        actions.onDeletedShown()
    }
    val errorMessage = state.error?.let { errorText(it) }?.let { it.title + ". " + it.message }
    LaunchedEffect(state.error) {
        if (errorMessage == null) return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(errorMessage) }
        actions.onErrorShown()
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            FtTopBar(title = stringResource(R.string.archived_title), onBack = actions.onBack)
            when {
                state.isLoading -> Unit

                state.personas.isEmpty() ->
                    EmptyState(
                        title = stringResource(R.string.archived_empty_title),
                        message = stringResource(R.string.archived_empty_message),
                        modifier = Modifier.weight(1f)
                    )

                else ->
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        items(state.personas, key = { it.id }) { persona ->
                            PersonaCard(name = persona.name, goal = persona.goal) {
                                val deleteDescription = stringResource(R.string.action_delete_persona, persona.name)
                                FtTextButton(
                                    text = stringResource(R.string.action_delete),
                                    onClick = { actions.onDelete(persona.id) },
                                    muted = true,
                                    modifier = Modifier.semantics { contentDescription = deleteDescription }
                                )
                                val description = stringResource(R.string.action_restore_persona, persona.name)
                                SecondaryButton(
                                    text = stringResource(R.string.action_restore),
                                    onClick = { actions.onRestore(persona.id) },
                                    modifier = Modifier.semantics { contentDescription = description }
                                )
                            }
                        }
                    }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    state.confirmDelete?.let { persona ->
        ConfirmDialog(
            title = stringResource(R.string.delete_persona_title, persona.name),
            message = stringResource(R.string.delete_persona_message),
            confirmLabel = stringResource(R.string.action_delete_for_good),
            cancelLabel = stringResource(R.string.action_cancel),
            onConfirm = actions.onDeleteConfirm,
            onDismiss = actions.onDeleteCancel,
            inProgressLabel = if (state.isDeleting) stringResource(R.string.deleting) else null
        )
    }
}

@PreviewLightDark
@Composable
private fun ArchivedPersonasScreenPreview() {
    FocusTubeTheme {
        ArchivedPersonasScreen(
            state =
                ArchivedPersonasUiState(
                    isLoading = false,
                    personas = listOf(Persona(2, "Cooking", null, Region.Defaults, Instant.fromEpochMilliseconds(0)))
                ),
            actions = ArchivedPersonasActions(onBack = {}, onRestore = {})
        )
    }
}
