package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.repository.PersonaRepository
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Deletes an archived persona for good (ARCHITECTURE "Delete for good"): waits for its running
 * background work (every [PersonaWork], nested in a fixed order so it can't deadlock), deletes all
 * of its rows in one transaction and its preference keys ([PersonaRepository.delete]), then forgets
 * its in-memory state. Active personas are refused: archive first. There is no Undo.
 */
class DeletePersonaUseCase @Inject constructor(
    private val personas: PersonaRepository,
    private val work: Set<@JvmSuppressWildcards PersonaWork>
) {
    /** What happened. */
    enum class Result {
        Deleted,

        /** Refused: the persona is active (or was restored while waiting). */
        NotArchived,

        /** Nothing to delete: no persona with this id. */
        NotFound,

        /** The delete itself failed; nothing was removed (one transaction). */
        Failed
    }

    suspend operator fun invoke(id: Long): Result {
        val persona = personas.observe(id).first() ?: return Result.NotFound
        if (!persona.isArchived) return Result.NotArchived
        val ordered = work.sortedBy { it.nestingOrder }
        val result = whileAllIdle(ordered, id) {
            // Checked again: a Restore may have happened while a job was finishing.
            val now = personas.observe(id).first()
            when {
                now == null -> Result.NotFound

                !now.isArchived -> Result.NotArchived

                else -> try {
                    personas.delete(id)
                    Result.Deleted
                } catch (e: CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                    Result.Failed
                }
            }
        }
        if (result == Result.Deleted) ordered.forEach { it.forget(id) }
        return result
    }

    /** Runs [block] once every job in [jobs] is idle for the persona, holding new runs back. */
    private suspend fun <T> whileAllIdle(jobs: List<PersonaWork>, personaId: Long, block: suspend () -> T): T =
        if (jobs.isEmpty()) {
            block()
        } else {
            jobs.first().whileIdle(personaId) { whileAllIdle(jobs.drop(1), personaId, block) }
        }
}
