package dev.aladins.focustube.domain.repository

/**
 * How videos' content fits a goal, roadmap stage or AI search, judged by OpenAI from their captions
 * (ARCHITECTURE "Content judging"). Stop 1 of Milestone 10 adds only the cleanup; judging comes in stop 2.
 */
interface ContentScoreRepository {
    /** Drops scores judged more than 30 days ago (saved picks, roadmaps and searches keep their own reasons). */
    suspend fun removeStale()
}
