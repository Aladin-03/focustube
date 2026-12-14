package dev.aladins.focustube.data.mapper

import dev.aladins.focustube.data.local.entity.PickBatchEntity
import dev.aladins.focustube.data.local.entity.PickRow
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.PickBatch
import kotlin.time.Instant

fun PickRow.toDomain(): Pick = Pick(
    video = video.toDomain(),
    rank = rank,
    page = page,
    reason = reason,
    level = level.toLevel(),
    isNewVoice = isNewVoice,
    contentChecked = contentChecked,
    lang = lang
)

fun PickBatchEntity.toDomain(picks: List<Pick>, phrases: List<String>): PickBatch = PickBatch(
    id = id,
    personaId = personaId,
    createdAt = Instant.fromEpochMilliseconds(createdAt),
    regions = regions.toRegions(),
    goalHash = goalHash,
    phrases = phrases,
    picks = picks,
    languages = ContentLanguages.fromStored(languages)
)

/** Stored level: "BEGINNER", "INTERMEDIATE", "ADVANCED". */
fun Level.toStored(): String = name.uppercase()
