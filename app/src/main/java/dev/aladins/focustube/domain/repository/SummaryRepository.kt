package dev.aladins.focustube.domain.repository

/**
 * Summarize results per video (ARCHITECTURE "Summarize"). Stop 1 of Milestone 10 adds only the
 * cleanup; Summarize comes in stop 4.
 */
interface SummaryRepository {
    /** The 30-day rule: drops summaries written more than 30 days ago (their videos may then go too). */
    suspend fun removeStale()
}
