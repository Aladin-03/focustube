package dev.aladins.focustube.domain.usecase

/**
 * A per-persona background job (or its in-memory state), so a persona delete can wait for it and
 * then forget it ([DeletePersonaUseCase]). Every new per-persona job implements this and is bound in
 * `di/PersonaWorkModule`.
 */
interface PersonaWork {
    /** Where this job's lock sits in the delete's fixed nesting (picks, roadmap, search, feed sync, relevance). */
    val nestingOrder: Int

    /** Waits until this persona's running job (if any) ends, then runs [block] with new runs held back. */
    suspend fun <T> whileIdle(personaId: Long, block: suspend () -> T): T

    /** Forgets this persona's in-memory state: run state, lock, retry cache. */
    fun forget(personaId: Long)

    companion object {
        const val PICKS = 0
        const val ROADMAP = 1
        const val SEARCH = 2
        const val FEED_SYNC = 3
        const val RELEVANCE = 4

        /** No lock of its own (only pending state to forget). */
        const val NO_LOCK = 5
    }
}
