package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.testing.FakePersonaRepository
import dev.aladins.focustube.testing.persona
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeletePersonaUseCaseTest {
    private val repo = FakePersonaRepository(
        listOf(persona(1, "Guitar", goal = "Learn"), persona(2, "Test", goal = "Learn", archivedMinute = 3)),
        currentId = 1
    )

    /** A per-persona job: [run] holds its lock until [gate] opens, then works only if the persona still exists. */
    private class FakeJob(private val personas: PersonaRepository, override val nestingOrder: Int) : PersonaWork {
        private val lock = Mutex()
        val forgotten = mutableListOf<Long>()
        val log = mutableListOf<String>()

        suspend fun run(personaId: Long, gate: CompletableDeferred<Unit>) = lock.withLock {
            gate.await()
            log += if (personas.observe(personaId).first() == null) "stopped" else "worked"
        }

        override suspend fun <T> whileIdle(personaId: Long, block: suspend () -> T): T = lock.withLock {
            log += "delete"
            block()
        }

        override fun forget(personaId: Long) {
            forgotten += personaId
        }
    }

    @Test
    fun refusesAnActiveOrMissingPersona_andChangesNothing() = runTest {
        val job = FakeJob(repo, PersonaWork.PICKS)
        val delete = DeletePersonaUseCase(repo, setOf(job))
        assertEquals(DeletePersonaUseCase.Result.NotArchived, delete(1))
        assertEquals(DeletePersonaUseCase.Result.NotFound, delete(99))
        assertTrue(repo.deleted.isEmpty())
        assertTrue(job.forgotten.isEmpty())
    }

    @Test
    fun deletesAnArchivedPersona_andEveryJobForgetsIt() = runTest {
        val jobs = (0..5).map { FakeJob(repo, it) }
        assertEquals(DeletePersonaUseCase.Result.Deleted, DeletePersonaUseCase(repo, jobs.toSet())(2))
        assertEquals(listOf(2L), repo.deleted)
        assertTrue(jobs.all { it.forgotten == listOf(2L) })
        assertEquals(listOf("Guitar"), repo.observeActive().first().map { it.name })
    }

    @Test
    fun waitsForARunningJob_andAJobQueuedBehindItStops() = runTest {
        val job = FakeJob(repo, PersonaWork.PICKS)
        val delete = DeletePersonaUseCase(repo, setOf(job))
        val running = CompletableDeferred<Unit>()
        launch { job.run(2, running) }
        runCurrent()
        val result = async { delete(2) }
        runCurrent()
        val queued = CompletableDeferred<Unit>().apply { complete(Unit) }
        launch { job.run(2, queued) }
        runCurrent()
        assertFalse(result.isCompleted) // waiting for the running job
        assertTrue(repo.deleted.isEmpty())

        running.complete(Unit)
        assertEquals(DeletePersonaUseCase.Result.Deleted, result.await())
        runCurrent()
        assertEquals(listOf("worked", "delete", "stopped"), job.log)
    }

    @Test
    fun aFailedDeleteForgetsNothing() = runTest {
        val job = FakeJob(repo, PersonaWork.PICKS)
        repo.failDelete = true
        assertEquals(DeletePersonaUseCase.Result.Failed, DeletePersonaUseCase(repo, setOf(job))(2))
        assertTrue(job.forgotten.isEmpty())
        assertEquals(1, repo.observeArchived().first().size)
    }
}
