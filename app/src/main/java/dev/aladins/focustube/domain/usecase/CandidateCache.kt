package dev.aladins.focustube.domain.usecase

import java.util.concurrent.ConcurrentHashMap

/**
 * What a build gathered before its last OpenAI step failed, kept per persona while the app runs, so
 * Try again skips the paid steps (0 units). [K] says what it was gathered for (goal and regions,
 * topic and regions); a different key means a full build.
 */
class CandidateCache<K : Any, V : Any> {
    private val entries = ConcurrentHashMap<Long, Pair<K, V>>()

    fun put(personaId: Long, key: K, value: V) {
        entries[personaId] = key to value
    }

    /** The saved value if it was gathered for [key]. */
    fun get(personaId: Long, key: K): V? = entries[personaId]?.takeIf { it.first == key }?.second

    fun clear(personaId: Long) {
        entries.remove(personaId)
    }
}
