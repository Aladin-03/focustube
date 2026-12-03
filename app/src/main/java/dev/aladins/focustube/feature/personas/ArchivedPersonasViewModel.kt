package dev.aladins.focustube.feature.personas

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.usecase.DeletePersonaUseCase
import dev.aladins.focustube.domain.usecase.RestorePersonaUseCase
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Archived personas (04): lists them, restores one (it does not become current), and deletes one
 * for good after the confirm dialog. Which persona's dialog is open survives rotation and process
 * death (SavedStateHandle). The delete runs in the app scope, so leaving the screen doesn't stop it.
 */
@HiltViewModel
class ArchivedPersonasViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    repository: PersonaRepository,
    private val restorePersona: RestorePersonaUseCase,
    private val deletePersona: DeletePersonaUseCase,
    @ApplicationScope private val appScope: CoroutineScope
) : ViewModel() {
    private val local = MutableStateFlow(Local())

    private data class Local(
        val isDeleting: Boolean = false,
        val deletedName: String? = null,
        val error: AppError? = null
    )

    val uiState: StateFlow<ArchivedPersonasUiState> =
        combine(repository.observeArchived(), savedState.getStateFlow<Long?>(CONFIRM_KEY, null), local) { list, id, l ->
            ArchivedPersonasUiState(
                isLoading = false,
                personas = list,
                confirmDelete = id?.let { wanted -> list.firstOrNull { it.id == wanted } },
                isDeleting = l.isDeleting,
                deletedName = l.deletedName,
                error = l.error
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ArchivedPersonasUiState())

    fun onRestore(id: Long) {
        viewModelScope.launch { restorePersona(id) }
    }

    /** Opens "Delete [name] for good?". */
    fun onDelete(id: Long) {
        if (local.value.isDeleting) return
        savedState[CONFIRM_KEY] = id
    }

    /** Cancel (not while the delete runs). */
    fun onDeleteCancel() {
        if (local.value.isDeleting) return
        savedState[CONFIRM_KEY] = null
    }

    /** Delete for good: the dialog shows "Deleting…" until it's done, then closes. No Undo. */
    fun onDeleteConfirm() {
        val persona = uiState.value.confirmDelete ?: return
        if (local.value.isDeleting) return
        local.update { it.copy(isDeleting = true) }
        appScope.launch {
            val result = deletePersona(persona.id)
            savedState[CONFIRM_KEY] = null
            local.update {
                when (result) {
                    DeletePersonaUseCase.Result.Deleted -> Local(deletedName = persona.name)

                    DeletePersonaUseCase.Result.Failed -> Local(error = AppError.Unknown)

                    // Restored or already gone meanwhile: just close.
                    else -> Local()
                }
            }
        }
    }

    fun onDeletedShown() = local.update { it.copy(deletedName = null) }

    fun onErrorShown() = local.update { it.copy(error = null) }

    internal companion object {
        const val CONFIRM_KEY = "confirm_delete_persona_id"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
