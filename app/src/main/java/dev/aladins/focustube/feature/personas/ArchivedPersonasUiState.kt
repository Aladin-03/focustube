package dev.aladins.focustube.feature.personas

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.domain.model.Persona

/** Everything Archived personas (04) shows. */
data class ArchivedPersonasUiState(
    val isLoading: Boolean = true,
    /** Most recently archived first. */
    val personas: List<Persona> = emptyList(),
    /** The persona whose "Delete for good?" dialog is open, or null. */
    val confirmDelete: Persona? = null,
    /** The delete is running (it waits for the persona's background work): "Deleting…". */
    val isDeleting: Boolean = false,
    /** Name of the persona just deleted, for the one-time "[name] deleted" snackbar. */
    val deletedName: String? = null,
    /** The delete failed (nothing was removed): the generic error, once. */
    val error: AppError? = null
)
