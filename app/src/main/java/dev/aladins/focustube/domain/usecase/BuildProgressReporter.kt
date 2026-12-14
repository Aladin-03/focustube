package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.BuildProgress
import dev.aladins.focustube.domain.model.BuildStep
import kotlin.time.Clock

/**
 * Moves one build's [BuildProgress] on and hands it to [publish]: every step change at once, counts
 * at most every [EVERY_MS] (the last count of a step and a change of the paused flag always go).
 * Shared by For you, Show more, roadmaps and AI search.
 */
class BuildProgressReporter(
    start: BuildProgress,
    private val clock: Clock,
    private val publish: (BuildProgress) -> Unit
) {
    var current: BuildProgress = start
        private set
    private var lastAt = Long.MIN_VALUE

    init {
        publish(start)
    }

    fun step(step: BuildStep, total: Int = 0) = send(current.at(step, total), force = true)

    fun count(done: Int, total: Int) = send(current.count(done, total), force = done >= total || total != current.total)

    /** Caption reading: [done] of [total], and whether captions are paused. */
    fun reading(done: Int, total: Int, paused: Boolean) = send(
        current.count(done, total).copy(captionsPaused = paused),
        force =
            paused != current.captionsPaused || done >= total
    )

    @Synchronized
    private fun send(next: BuildProgress, force: Boolean) {
        current = next
        val now = clock.now().toEpochMilliseconds()
        if (!force && now - lastAt < EVERY_MS) return
        lastAt = now
        publish(next)
    }

    companion object {
        /** Counts are published at most this often. */
        const val EVERY_MS = 250L
    }
}
