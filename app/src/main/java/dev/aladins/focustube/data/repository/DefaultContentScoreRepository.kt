package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.local.dao.ContentScoreDao
import dev.aladins.focustube.data.local.entity.ContentScoreEntity
import dev.aladins.focustube.data.mapper.toLevel
import dev.aladins.focustube.data.remote.openai.JudgeDebugSwitch
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.openai.prompts.JudgeAnswer
import dev.aladins.focustube.data.remote.openai.prompts.JudgeContentPrompt
import dev.aladins.focustube.data.remote.openai.prompts.toVerdicts
import dev.aladins.focustube.domain.model.ContentVerdict
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.JudgeInput
import dev.aladins.focustube.domain.repository.ContentScoreRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** [ContentScoreRepository] on [JudgeContentPrompt] and `content_score`. */
@Singleton
class DefaultContentScoreRepository @Inject constructor(
    private val dao: ContentScoreDao,
    private val openAi: OpenAiDataSource,
    private val debugSwitch: JudgeDebugSwitch,
    private val clock: Clock
) : ContentScoreRepository {
    override suspend fun saved(
        personaId: Long,
        context: JudgeContext,
        videoIds: Collection<String>
    ): Map<String, ContentVerdict> {
        val cutoff = (clock.now() - MAX_AGE).toEpochMilliseconds()
        val wanted = videoIds.toSet()
        return dao.forContext(personaId, GoalHash.forContent(context))
            .filter { it.videoId in wanted && it.scoredAt >= cutoff }
            .associate { it.videoId to it.toVerdict() }
    }

    override suspend fun judge(
        personaId: Long,
        context: JudgeContext,
        feedback: FeedbackSummary,
        inputs: List<JudgeInput>
    ): AppResult<List<ContentVerdict>> {
        if (inputs.isEmpty()) return AppResult.Success(emptyList())
        if (debugSwitch.forceFail) return AppResult.Failure(AppError.OpenAiBadResponse)
        val answer =
            openAi.chatJson(
                system = JudgeContentPrompt.system(context),
                user = JudgeContentPrompt.user(context, feedback, inputs),
                deserializer = JudgeAnswer.serializer(),
                // Most of the group judged is enough; a missing video just stays unjudged.
                isUsable = { it.toVerdicts(inputs).size * 2 >= inputs.size }
            )
        val verdicts =
            when (answer) {
                is AppResult.Failure -> return answer
                is AppResult.Success -> answer.value.toVerdicts(inputs)
            }
        val hash = GoalHash.forContent(context)
        val now = clock.now().toEpochMilliseconds()
        dao.upsert(
            verdicts.map {
                ContentScoreEntity(
                    personaId = personaId,
                    videoId = it.videoId,
                    contextHash = hash,
                    fit = it.fit,
                    delivers = it.delivers,
                    level = it.level?.name?.uppercase(),
                    reason = it.reason,
                    languages = it.languages.joinToString(","),
                    scoredAt = now
                )
            }
        )
        return AppResult.Success(verdicts)
    }

    override suspend fun removeStale() {
        dao.deleteOlderThan((clock.now() - MAX_AGE).toEpochMilliseconds())
    }

    private fun ContentScoreEntity.toVerdict() = ContentVerdict(
        videoId = videoId,
        fit = fit,
        delivers = delivers,
        level = level.toLevel(),
        reason = reason,
        languages = languages.split(',').filter { it.isNotBlank() }
    )

    private companion object {
        val MAX_AGE = 30.days
    }
}
