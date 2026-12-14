package dev.aladins.focustube.data.mapper

import dev.aladins.focustube.data.local.entity.RoadmapEntity
import dev.aladins.focustube.data.local.entity.RoadmapStageEntity
import dev.aladins.focustube.data.local.entity.RoadmapSummaryRow
import dev.aladins.focustube.data.local.entity.RoadmapVideoRow
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.Roadmap
import dev.aladins.focustube.domain.model.RoadmapStage
import dev.aladins.focustube.domain.model.RoadmapSummary
import dev.aladins.focustube.domain.model.RoadmapVideo
import dev.aladins.focustube.domain.model.StageName
import kotlin.time.Instant

/** Stored stage name: "INTRO" … "PRO". */
fun StageName.toStored(): String = name.uppercase()

/** "Beginner", "BEGINNER" -> [StageName]; anything else is null. */
fun String.toStageName(): StageName? = StageName.entries.firstOrNull { it.name.equals(trim(), ignoreCase = true) }

fun RoadmapSummaryRow.toDomain(): RoadmapSummary =
    RoadmapSummary(roadmap.id, roadmap.topic, stageCount, doneCount, Instant.fromEpochMilliseconds(roadmap.builtAt))

/** A roadmap with its stages (unknown stored names are skipped) and their videos. */
fun RoadmapEntity.toDomain(stages: List<RoadmapStageEntity>, videos: List<RoadmapVideoRow>): Roadmap {
    val byStage = videos.groupBy { it.stagePosition }
    return Roadmap(
        id = id,
        personaId = personaId,
        topic = topic,
        regions = regions.toRegions(),
        createdAt = Instant.fromEpochMilliseconds(createdAt),
        builtAt = Instant.fromEpochMilliseconds(builtAt),
        stages = stages.mapNotNull { s ->
            val name = s.name.toStageName() ?: return@mapNotNull null
            RoadmapStage(
                position = s.position,
                name = name,
                learnLine = s.learnLine,
                doneAt = s.doneAt?.let(Instant::fromEpochMilliseconds),
                videos = byStage[s.position].orEmpty().sortedBy { it.rank }.map {
                    RoadmapVideo(it.video.toDomain(), it.rank, it.reason, it.isNewVoice, it.contentChecked, it.lang)
                }
            )
        },
        languages = ContentLanguages.fromStored(languages)
    )
}
