package dev.aladins.focustube.testing

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ContentVerdict
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.JudgeInput
import dev.aladins.focustube.domain.repository.ContentScoreRepository

/**
 * [ContentScoreRepository] that judges each video with [verdict] (by default fit 70, delivers 80,
 * reason "Judged <id>", so equal scores keep title order), saves in memory per context, and records
 * every call. [failWhen] makes a group fail (by default never).
 */
class FakeContentScoreRepository(
    var verdict: (JudgeContext, JudgeInput) -> ContentVerdict? = { _, input -> ok(input.candidate.video.id) },
    var failWhen: (List<JudgeInput>) -> Boolean = { false }
) : ContentScoreRepository {
    val saved = mutableMapOf<Pair<JudgeContext, String>, ContentVerdict>()

    /** Every judge call: its context and the inputs sent. */
    val calls = mutableListOf<Pair<JudgeContext, List<JudgeInput>>>()
    var staleRemoved = 0

    override suspend fun saved(
        personaId: Long,
        context: JudgeContext,
        videoIds: Collection<String>
    ): Map<String, ContentVerdict> = videoIds.mapNotNull { id -> saved[context to id]?.let { id to it } }.toMap()

    override suspend fun judge(
        personaId: Long,
        context: JudgeContext,
        feedback: FeedbackSummary,
        inputs: List<JudgeInput>
    ): AppResult<List<ContentVerdict>> {
        synchronized(calls) { calls += context to inputs }
        if (failWhen(inputs)) return AppResult.Failure(AppError.OpenAiBadResponse)
        val verdicts = inputs.mapNotNull { verdict(context, it) }
        synchronized(saved) { verdicts.forEach { saved[context to it.videoId] = it } }
        return AppResult.Success(verdicts)
    }

    override suspend fun removeStale() {
        staleRemoved++
    }

    companion object {
        fun ok(id: String, fit: Int = 70, delivers: Int = 80) =
            ContentVerdict(id, fit, delivers, null, "Judged $id", listOf("en"))
    }
}
