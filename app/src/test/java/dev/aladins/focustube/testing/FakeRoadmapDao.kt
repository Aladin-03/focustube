package dev.aladins.focustube.testing

import dev.aladins.focustube.data.local.dao.RoadmapDao
import dev.aladins.focustube.data.local.entity.RoadmapEntity
import dev.aladins.focustube.data.local.entity.RoadmapStageEntity
import dev.aladins.focustube.data.local.entity.RoadmapSummaryRow
import dev.aladins.focustube.data.local.entity.RoadmapVideoEntity
import dev.aladins.focustube.data.local.entity.RoadmapVideoRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory [RoadmapDao]; video details come from [videos]. Enforces one roadmap per persona and topic. */
class FakeRoadmapDao(private val videos: FakeVideoDao) : RoadmapDao {
    val roadmaps = MutableStateFlow<Map<Long, RoadmapEntity>>(emptyMap())
    val stages = MutableStateFlow<List<RoadmapStageEntity>>(emptyList())
    val roadmapVideos = MutableStateFlow<List<RoadmapVideoEntity>>(emptyList())
    private var nextId = 1L

    override fun observeSummaries(personaId: Long): Flow<List<RoadmapSummaryRow>> = combine(roadmaps, stages) {
            all,
            st
        ->
        all.values.filter { it.personaId == personaId }
            .sortedWith(compareByDescending<RoadmapEntity> { it.createdAt }.thenByDescending { it.id })
            .map { r ->
                val mine = st.filter { it.roadmapId == r.id }
                RoadmapSummaryRow(r, mine.size, mine.count { it.doneAt != null })
            }
    }

    override fun observe(id: Long): Flow<RoadmapEntity?> = roadmaps.map { it[id] }

    override suspend fun get(id: Long): RoadmapEntity? = roadmaps.value[id]

    override suspend fun findByTopic(personaId: Long, topicNormalized: String): RoadmapEntity? =
        roadmaps.value.values.firstOrNull { it.personaId == personaId && it.topicNormalized == topicNormalized }

    override fun observeStages(roadmapId: Long): Flow<List<RoadmapStageEntity>> =
        stages.map { list -> list.filter { it.roadmapId == roadmapId }.sortedBy { it.position } }

    override suspend fun stages(roadmapId: Long): List<RoadmapStageEntity> =
        stages.value.filter { it.roadmapId == roadmapId }.sortedBy { it.position }

    override fun observeVideos(roadmapId: Long): Flow<List<RoadmapVideoRow>> = combine(roadmapVideos, videos.rows) {
            list,
            rows
        ->
        list.filter {
            it.roadmapId == roadmapId
        }.sortedWith(compareBy({ it.stagePosition }, { it.rank })).mapNotNull { v ->
            rows[v.videoId]?.let {
                RoadmapVideoRow(it, v.stagePosition, v.rank, v.reason, v.isNewVoice, v.contentChecked, v.lang)
            }
        }
    }

    override suspend fun insert(roadmap: RoadmapEntity): Long {
        check(findByTopic(roadmap.personaId, roadmap.topicNormalized) == null) { "one roadmap per persona and topic" }
        val id = nextId++
        roadmaps.update { it + (id to roadmap.copy(id = id)) }
        return id
    }

    override suspend fun update(roadmap: RoadmapEntity) = roadmaps.update { it + (roadmap.id to roadmap) }

    override suspend fun insertStages(stages: List<RoadmapStageEntity>) = this.stages.update { it + stages }

    override suspend fun insertVideos(videos: List<RoadmapVideoEntity>) = roadmapVideos.update { it + videos }

    override suspend fun deleteStages(roadmapId: Long) = stages.update { list ->
        list.filterNot {
            it.roadmapId ==
                roadmapId
        }
    }

    override suspend fun deleteVideos(roadmapId: Long) = roadmapVideos.update { list ->
        list.filterNot {
            it.roadmapId ==
                roadmapId
        }
    }

    override suspend fun setDone(roadmapId: Long, position: Int, doneAt: Long?) = stages.update { list ->
        list.map { if (it.roadmapId == roadmapId && it.position == position) it.copy(doneAt = doneAt) else it }
    }

    override suspend fun delete(id: Long) {
        roadmaps.update { it - id }
        deleteStages(id)
        deleteVideos(id)
    }

    override suspend fun deleteForPersona(personaId: Long) {
        val ids = roadmaps.value.values.filter { it.personaId == personaId }.map { it.id }.toSet()
        roadmaps.update { map -> map.filterKeys { it !in ids } }
        stages.update { list -> list.filterNot { it.roadmapId in ids } } // the cascade
        roadmapVideos.update { list -> list.filterNot { it.roadmapId in ids } }
    }

    override suspend fun roadmapIds(personaId: Long): List<Long> =
        roadmaps.value.values.filter { it.personaId == personaId }.map { it.id }
}
