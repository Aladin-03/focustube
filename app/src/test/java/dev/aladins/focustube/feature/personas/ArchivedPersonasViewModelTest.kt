package dev.aladins.focustube.feature.personas

import androidx.lifecycle.SavedStateHandle
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.domain.usecase.DeletePersonaUseCase
import dev.aladins.focustube.domain.usecase.PersonaWork
import dev.aladins.focustube.domain.usecase.RestorePersonaUseCase
import dev.aladins.focustube.testing.FakePersonaRepository
import dev.aladins.focustube.testing.MainDispatcherRule
import dev.aladins.focustube.testing.persona
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Archived personas (04): the delete dialog, "Deleting…", the snackbar event and the empty state. */
@OptIn(ExperimentalCoroutinesApi::class)
class ArchivedPersonasViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val repo = FakePersonaRepository(
        listOf(persona(1, "Guitar"), persona(2, "Test", archivedMinute = 3), persona(3, "Data", archivedMinute = 2)),
        currentId = 1
    )

    /** A job that is running until [running] completes, so the delete has to wait. */
    private val running = CompletableDeferred<Unit>()
    private val slowJob = object : PersonaWork {
        override val nestingOrder = PersonaWork.PICKS

        override suspend fun <T> whileIdle(personaId: Long, block: suspend () -> T): T {
            running.await()
            return block()
        }

        override fun forget(personaId: Long) = Unit
    }

    /** Lets everything run, including the delete launched in the app scope (the background scope). */
    private fun TestScope.settle() = repeat(5) {
        advanceUntilIdle()
        runCurrent()
    }

    private fun TestScope.screen(saved: SavedStateHandle = SavedStateHandle()) = ArchivedPersonasViewModel(
        saved,
        repo,
        RestorePersonaUseCase(repo),
        DeletePersonaUseCase(repo, setOf(slowJob)),
        backgroundScope
    ).also { vm ->
        backgroundScope.launch { vm.uiState.collect {} }
        settle()
    }

    @Test
    fun deleteAsksFirst_cancelKeepsIt() = runTest {
        val vm = screen()
        vm.onDelete(2)
        settle()
        assertEquals("Test", vm.uiState.value.confirmDelete?.name)
        vm.onDeleteCancel()
        settle()
        assertNull(vm.uiState.value.confirmDelete)
        assertEquals(listOf("Test", "Data"), vm.uiState.value.personas.map { it.name })
        assertTrue(repo.deleted.isEmpty())
    }

    @Test
    fun confirmShowsDeletingUntilDone_thenClosesWithTheSnackbarEvent() = runTest {
        val vm = screen()
        vm.onDelete(2)
        settle()
        vm.onDeleteConfirm()
        runCurrent()
        assertTrue(vm.uiState.value.isDeleting)
        assertEquals("Test", vm.uiState.value.confirmDelete?.name)
        vm.onDeleteCancel() // disabled while deleting
        runCurrent()
        assertEquals("Test", vm.uiState.value.confirmDelete?.name)

        running.complete(Unit)
        settle()
        assertFalse(vm.uiState.value.isDeleting)
        assertNull(vm.uiState.value.confirmDelete)
        assertEquals("Test", vm.uiState.value.deletedName)
        assertEquals(listOf("Data"), vm.uiState.value.personas.map { it.name })
        vm.onDeletedShown()
        settle()
        assertNull(vm.uiState.value.deletedName)
    }

    @Test
    fun theLastOneGoneLeavesTheEmptyList_aFailureClosesWithTheGenericError() = runTest {
        running.complete(Unit)
        val vm = screen()
        vm.onDelete(2)
        vm.onDeleteConfirm()
        settle()
        repo.failDelete = true
        vm.onDelete(3)
        settle()
        vm.onDeleteConfirm()
        settle()
        assertNull(vm.uiState.value.confirmDelete)
        assertEquals(AppError.Unknown, vm.uiState.value.error)
        assertEquals(listOf("Data"), vm.uiState.value.personas.map { it.name })
        repo.failDelete = false
        vm.onErrorShown()
        vm.onDelete(3)
        settle()
        vm.onDeleteConfirm()
        settle()
        assertTrue(vm.uiState.value.personas.isEmpty())
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun theOpenDialogSurvivesARecreatedViewModel() = runTest {
        val saved = SavedStateHandle()
        screen(saved).onDelete(3)
        settle()
        val again = screen(saved)
        assertEquals("Data", again.uiState.value.confirmDelete?.name)
    }
}
