package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.format.normalizeText
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.local.dao.RoadmapDao
import dev.aladins.focustube.data.local.database.TransactionRunner
import dev.aladins.focustube.data.local.entity.RoadmapEntity
import dev.aladins.focustube.data.local.entity.RoadmapStageEntity
import dev.aladins.focustube.data.local.entity.RoadmapVideoEntity
import dev.aladins.focustube.data.mapper.toDomain
import dev.aladins.focustube.data.mapper.toRegions
import dev.aladins.focustube.data.mapper.toStageName
import dev.aladins.focustube.data.mapper.toStored
import dev.aladins.focustube.data.mapper.toStoredRegions
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.openai.prompts.AssignAnswer
import dev.aladins.focustube.data.remote.openai.prompts.AssignRoadmapPrompt
import dev.aladins.focustube.data.remote.openai.prompts.PlanAnswer
import dev.aladins.focustube.data.remote.openai.prompts.PlanRoadmapPrompt
import dev.aladins.focustube.data.remote.openai.prompts.PromptText
import dev.aladins.focustube.data.settings.AppPreferences
import dev.aladins.focustube.domain.model.AssignedVideo
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.PlannedStage
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.Roadmap
import dev.aladins.focustube.domain.model.RoadmapSummary
import dev.aladins.focustube.domain.model.StageName
import dev.aladins.focustube.domain.repository.RoadmapRepository
import dev.aladins.focustube.domain.usecase.nextStart
import dev.aladins.focustube.domain.usecase.orderRegions
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** [RoadmapRepository] on Room, DataStore (collapsed stages, region turns) and OpenAI. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class DefaultRoadmapRepository @Inject constructor(
    private val dao: RoadmapDao,
    private val preferences: AppPreferences,
    private val openAi: OpenAiDataSource,
    private val transaction: TransactionRunner,
    private val clock: Clock
) : RoadmapRepository {
    override fun observeSummaries(personaId: Long): Flow<List<RoadmapSummary>> =
        dao.observeSummaries(personaId).map { rows -> rows.map { it.toDomain() } }

    override fun observe(roadmapId: Long): Flow<Roadmap?> = dao.observe(roadmapId).flatMapLatest { roadmap ->
        if (roadmap == null) {
            flowOf(null)
        } else {
            combine(dao.observeStages(roadmapId), dao.observeVideos(roadmapId)) { stages, videos ->
                roadmap.toDomain(stages, videos)
            }
        }
    }

    override suspend fun findByTopic(personaId: Long, topic: String): Long? =
        dao.findByTopic(personaId, normalizeText(topic))?.id

    override suspend fun searchOrder(roadmapId: Long?, regions: List<Region>): List<Region> {
        val saved = roadmapId?.let { dao.get(it) }
        val before = saved?.regions?.toRegions().orEmpty()
        val start = roadmapId?.let { preferences.roadmapRegionStart(it) } ?: 0
        return orderRegions(regions, before, start)
    }

    override suspend fun plan(
        topic: String,
        goal: String,
        feedback: FeedbackSummary,
        languages: ContentLanguages
    ): AppResult<List<PlannedStage>> {
        val told = if (languages.isEnglishOnly) emptyList() else languages.groups
        val answer = openAi.chatJson(
            system = PlanRoadmapPrompt.SYSTEM,
            user = PlanRoadmapPrompt.user(topic, goal, feedback, told),
            deserializer = PlanAnswer.serializer(),
            isUsable = { planned(it, topic).size >= MIN_STAGES },
            unusable = AppError.TooFewStages
        )
        return when (answer) {
            is AppResult.Failure -> answer
            is AppResult.Success -> AppResult.Success(planned(answer.value, topic))
        }
    }

    override suspend fun assign(
        topic: String,
        stages: List<PlannedStage>,
        candidates: List<Candidate>,
        foundFor: Map<String, Int>
    ): AppResult<List<List<AssignedVideo>>> {
        val answer = openAi.chatJson(
            system = AssignRoadmapPrompt.SYSTEM,
            user = AssignRoadmapPrompt.user(topic, stages, candidates, foundFor.mapValues { it.value + 1 }),
            deserializer = AssignAnswer.serializer(),
            isUsable = { assigned(it, stages.size, candidates).any { stage -> stage.isNotEmpty() } }
        )
        return when (answer) {
            is AppResult.Failure -> answer
            is AppResult.Success -> AppResult.Success(assigned(answer.value, stages.size, candidates))
        }
    }

    override suspend fun save(
        personaId: Long,
        roadmapId: Long?,
        topic: String,
        regions: List<Region>,
        stages: List<PlannedStage>,
        videos: List<List<AssignedVideo>>,
        searches: Int,
        languages: ContentLanguages
    ): Long {
        val now = clock.now().toEpochMilliseconds()
        val start = roadmapId?.let { preferences.roadmapRegionStart(it) } ?: 0
        val id = transaction {
            val old = roadmapId?.let { dao.get(it) }
            val doneByName = roadmapId?.let { id -> dao.stages(id).associate { it.name to it.doneAt } }.orEmpty()
            val id =
                if (old == null) {
                    dao.insert(
                        RoadmapEntity(
                            personaId = personaId,
                            topic = PromptText.oneLine(topic),
                            topicNormalized = normalizeText(topic),
                            regions = regions.toStoredRegions(),
                            createdAt = now,
                            builtAt = now,
                            languages = languages.stored
                        )
                    )
                } else {
                    dao.update(
                        old.copy(regions = regions.toStoredRegions(), builtAt = now, languages = languages.stored)
                    )
                    dao.deleteVideos(old.id)
                    dao.deleteStages(old.id)
                    old.id
                }
            dao.insertStages(
                stages.mapIndexed { i, s ->
                    RoadmapStageEntity(id, i, s.name.toStored(), s.learnLine, doneByName[s.name.toStored()])
                }
            )
            dao.insertVideos(
                videos.flatMapIndexed { stage, list ->
                    list.mapIndexed { rank, v ->
                        RoadmapVideoEntity(
                            id,
                            v.candidate.video.id,
                            stage,
                            rank,
                            v.reason,
                            v.candidate.isSmallCreator,
                            lang = v.lang,
                            contentChecked = v.contentChecked
                        )
                    }
                }
            )
            id
        }
        preferences.setRoadmapRegionStart(id, nextStart(start, searches, regions.size))
        return id
    }

    override suspend fun setStageDone(roadmapId: Long, stage: StageName, position: Int, done: Boolean) {
        dao.setDone(roadmapId, position, if (done) clock.now().toEpochMilliseconds() else null)
        preferences.setRoadmapStageCollapsed(roadmapId, stage.toStored(), collapsed = done)
    }

    override fun observeCollapsed(roadmapId: Long): Flow<Set<StageName>> =
        preferences.roadmapCollapsed(roadmapId).map { names -> names.mapNotNull { it.toStageName() }.toSet() }

    override suspend fun setCollapsed(roadmapId: Long, stage: StageName, collapsed: Boolean) =
        preferences.setRoadmapStageCollapsed(roadmapId, stage.toStored(), collapsed)

    override suspend fun delete(roadmapId: Long) {
        dao.delete(roadmapId)
        preferences.clearRoadmap(roadmapId)
    }

    /**
     * Known stage names only, each once (the first), in learning order, at most [MAX_STAGES]. A blank
     * search phrase becomes "topic + stage".
     */
    private fun planned(answer: PlanAnswer, topic: String): List<PlannedStage> = answer.stages
        .mapNotNull { item ->
            val name = item.name.toStageName() ?: return@mapNotNull null
            val search = PromptText.clean(item.search).ifBlank { "${PromptText.oneLine(topic)} ${name.name}" }
            PlannedStage(name, PromptText.oneLine(item.learn), search)
        }
        .distinctBy { it.name }
        .sortedBy { it.name.ordinal }
        .take(MAX_STAGES)

    /**
     * Per stage (in order), the candidates OpenAI chose: known numbers with a reason, at most
     * [MAX_PER_STAGE], and a video already used by an earlier stage is dropped (the first stage wins).
     */
    private fun assigned(
        answer: AssignAnswer,
        stageCount: Int,
        candidates: List<Candidate>
    ): List<List<AssignedVideo>> {
        val used = mutableSetOf<Int>()
        val byStage = answer.stages.groupBy { it.stage }
        return (1..stageCount).map { stage ->
            byStage[stage].orEmpty()
                .flatMap { it.videos }
                .filter { it.n in 1..candidates.size && it.reason.isNotBlank() }
                .distinctBy { it.n }
                .filter { it.n !in used }
                .take(MAX_PER_STAGE)
                .onEach { used += it.n }
                .map { AssignedVideo(candidates[it.n - 1], PromptText.oneLine(it.reason)) }
        }
    }

    private companion object {
        const val MIN_STAGES = 2
        const val MAX_STAGES = 5
        const val MAX_PER_STAGE = 6
    }
}
