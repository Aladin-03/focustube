package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.AssignedVideo
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.PlannedStage
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.Roadmap
import dev.aladins.focustube.domain.model.RoadmapSummary
import dev.aladins.focustube.domain.model.StageName
import kotlinx.coroutines.flow.Flow

/** Saved roadmaps (one per persona and topic), their Done ticks and collapsed stages, and the two OpenAI steps. */
interface RoadmapRepository {
    fun observeSummaries(personaId: Long): Flow<List<RoadmapSummary>>

    /** A roadmap with its stages and videos, or null once deleted. */
    fun observe(roadmapId: Long): Flow<Roadmap?>

    /** The id of the persona's roadmap on [topic] (ignoring case and spacing), if any. */
    suspend fun findByTopic(personaId: Long, topic: String): Long?

    /**
     * The order to search [regions] in for a build of roadmap [roadmapId] (null: a new one): regions
     * it wasn't built with go first, the rest take turns from where its last build stopped.
     */
    suspend fun searchOrder(roadmapId: Long?, regions: List<Region>): List<Region>

    /**
     * OpenAI plans 2 to 5 stages, in order, for the topic (too few: [AppError.TooFewStages]). Unless
     * [languages] is English only, the stages' search phrases take its groups in turn.
     */
    suspend fun plan(
        topic: String,
        goal: String,
        feedback: FeedbackSummary,
        languages: ContentLanguages
    ): AppResult<List<PlannedStage>>

    /**
     * OpenAI assigns up to 6 [candidates] to each stage, best first; a video is in one stage only
     * (the first wins). [foundFor]: the stage index (0-based) whose search found each candidate.
     */
    suspend fun assign(
        topic: String,
        stages: List<PlannedStage>,
        candidates: List<Candidate>,
        foundFor: Map<String, Int>
    ): AppResult<List<List<AssignedVideo>>>

    /**
     * Saves a build in one transaction: a new roadmap, or roadmap [roadmapId] rebuilt in place,
     * keeping the Done tick of each stage whose name it had before. [searches] (those in the
     * persona's regions) advances its region turn; [languages] is the choice it was built with.
     * Returns the roadmap id.
     */
    suspend fun save(
        personaId: Long,
        roadmapId: Long?,
        topic: String,
        regions: List<Region>,
        stages: List<PlannedStage>,
        videos: List<List<AssignedVideo>>,
        searches: Int,
        languages: ContentLanguages
    ): Long

    /** Ticks a stage Done (it collapses) or not (it opens again). */
    suspend fun setStageDone(roadmapId: Long, stage: StageName, position: Int, done: Boolean)

    /** Stage names the persona collapsed on roadmap [roadmapId]. */
    fun observeCollapsed(roadmapId: Long): Flow<Set<StageName>>

    suspend fun setCollapsed(roadmapId: Long, stage: StageName, collapsed: Boolean)

    /** Deletes a roadmap and what was remembered for it; History and Watch later are untouched. */
    suspend fun delete(roadmapId: Long)
}
