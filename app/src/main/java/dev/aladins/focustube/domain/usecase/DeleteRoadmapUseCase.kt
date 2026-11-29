package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.repository.RoadmapRepository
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
) {
    private val pendingIds = MutableStateFlow<Set<Long>>(emptySet())

    /** Roadmaps waiting for Undo or confirmation. */
    val pending: StateFlow<Set<Long>> = pendingIds.asStateFlow()

    fun request(roadmapId: Long) = pendingIds.update { it + roadmapId }

    fun undo(roadmapId: Long) = pendingIds.update { it - roadmapId }

    fun confirm(roadmapId: Long) {
        if (roadmapId !in pendingIds.value) return
        appScope.launch {
            roadmaps.delete(roadmapId)
            pendingIds.update { it - roadmapId }
        }
    }
}
