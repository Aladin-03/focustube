package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.repository.RoadmapRepository
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Delete roadmap with Undo, across screens: [request] (from the roadmap screen) only marks it
 * pending, so the list hides it and offers Undo; [confirm] deletes it for real (snackbar gone),
 * [undo] brings it back untouched. If the app stops first, nothing was deleted.
 */
@Singleton
class DeleteRoadmapUseCase @Inject constructor(
    private val roadmaps: RoadmapRepository,
    @ApplicationScope private val appScope: CoroutineScope
) : PersonaWork {
    private val pendingIds = MutableStateFlow<Set<Long>>(emptySet())

    /** Whose each pending roadmap is, so a persona delete can forget them. */
    private val owners = ConcurrentHashMap<Long, Long>()

    /** Roadmaps waiting for Undo or confirmation. */
    val pending: StateFlow<Set<Long>> = pendingIds.asStateFlow()

    fun request(personaId: Long, roadmapId: Long) {
        owners[roadmapId] = personaId
        pendingIds.update { it + roadmapId }
    }

    fun undo(roadmapId: Long) {
        owners.remove(roadmapId)
        pendingIds.update { it - roadmapId }
    }

    fun confirm(roadmapId: Long) {
        if (roadmapId !in pendingIds.value) return
        appScope.launch {
            roadmaps.delete(roadmapId)
            owners.remove(roadmapId)
            pendingIds.update { it - roadmapId }
        }
    }

    override val nestingOrder = PersonaWork.NO_LOCK

    override suspend fun <T> whileIdle(personaId: Long, block: suspend () -> T): T = block()

    override fun forget(personaId: Long) {
        val ids = owners.filterValues { it == personaId }.keys
        ids.forEach { owners.remove(it) }
        pendingIds.update { it - ids }
    }
}
