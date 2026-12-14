package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.local.dao.SummaryDao
import dev.aladins.focustube.data.local.entity.VideoSummaryEntity
import dev.aladins.focustube.data.mapper.toLevel
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.openai.prompts.SummarizePrompt
import dev.aladins.focustube.data.remote.openai.prompts.SummaryAnswer
import dev.aladins.focustube.domain.model.SummarySource
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.model.VideoSummary
import dev.aladins.focustube.domain.repository.SummaryRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** [SummaryRepository] on `video_summary` and [SummarizePrompt]. */
@Singleton
class DefaultSummaryRepository @Inject constructor(
    private val dao: SummaryDao,
    private val openAi: OpenAiDataSource,
    private val json: Json,
    private val clock: Clock
) : SummaryRepository {
    private val pointsSerializer = ListSerializer(String.serializer())

    override suspend fun saved(videoId: String): VideoSummary? {
        val row = dao.get(videoId) ?: return null
        if (row.promptVersion != SummarizePrompt.VERSION) return null
        if (row.createdAt < (clock.now() - MAX_AGE).toEpochMilliseconds()) return null
        val points = runCatching { json.decodeFromString(pointsSerializer, row.points) }.getOrNull() ?: return null
        val source = SummarySource.entries.firstOrNull { it.name.equals(row.source, ignoreCase = true) } ?: return null
        return VideoSummary(videoId, points, row.level.toLevel(), source)
    }

    override suspend fun summarize(video: Video, text: String, source: SummarySource): AppResult<VideoSummary> = when (
        val answer = openAi.chatJson(
            system = SummarizePrompt.SYSTEM,
            user = SummarizePrompt.user(video, text, source),
            deserializer = SummaryAnswer.serializer(),
            isUsable = { it.isUsable }
        )
    ) {
        is AppResult.Failure -> answer

        is AppResult.Success -> {
            val summary = VideoSummary(video.id, answer.value.usablePoints(), answer.value.level(), source)
            dao.upsert(
                VideoSummaryEntity(
                    videoId = video.id,
                    promptVersion = SummarizePrompt.VERSION,
                    source = source.name.uppercase(),
                    points = json.encodeToString(pointsSerializer, summary.points),
                    level = summary.level?.name?.uppercase(),
                    createdAt = clock.now().toEpochMilliseconds()
                )
            )
            AppResult.Success(summary)
        }
    }

    override suspend fun removeStale() {
        dao.deleteOlderThan((clock.now() - MAX_AGE).toEpochMilliseconds())
    }

    private companion object {
        val MAX_AGE = 30.days
    }
}
