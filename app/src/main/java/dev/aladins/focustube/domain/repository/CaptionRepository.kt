package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.domain.model.CaptionReading
import dev.aladins.focustube.domain.model.Video

/** Videos' trimmed captions for the AI (ARCHITECTURE "Caption reader"), saved once per video. */
interface CaptionRepository {
    /**
     * Captions for [videos]: saved ones for any of them (free), and downloads for the first
     * [downloads] that have none saved, within the app-wide budget (`CaptionBudget`), 2 at a time.
     * A video without caption tracks gives its description (and chapters) instead. Over the budget
     * or while YouTube blocks captions, the rest are simply left out (the caller judges them from
     * their description) and the reading is marked paused. Never fails and never waits for a block.
     * [onProgress] gets done and total of the first [downloads] videos, and whether captions are paused.
     */
    suspend fun read(
        videos: List<Video>,
        downloads: Int,
        onProgress: (done: Int, total: Int, paused: Boolean) -> Unit = { _, _, _ -> }
    ): CaptionReading

    /** The 30-day rule: drops captions read more than 30 days ago. */
    suspend fun removeStale()
}
