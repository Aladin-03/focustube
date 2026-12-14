package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ContentVerdict
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.JudgeInput

/**
 * How videos' content fits a goal, roadmap stage or AI search, judged by OpenAI from their captions
 * or descriptions (ARCHITECTURE "Content judging"), saved per persona, video and context.
 */
interface ContentScoreRepository {
    /** The persona's saved verdicts for [context] among [videoIds] (judged before, never asked again). */
    suspend fun saved(personaId: Long, context: JudgeContext, videoIds: Collection<String>): Map<String, ContentVerdict>

    /**
     * OpenAI judges [inputs] (one call, up to 8) against [context]; the valid verdicts are saved and
     * returned. Videos the answer leaves out have no verdict. Bad JSON is asked once more, then fails.
     */
    suspend fun judge(
        personaId: Long,
        context: JudgeContext,
        feedback: FeedbackSummary,
        inputs: List<JudgeInput>
    ): AppResult<List<ContentVerdict>>

    /** Drops scores judged more than 30 days ago (saved picks, roadmaps and searches keep their own reasons). */
    suspend fun removeStale()
}
