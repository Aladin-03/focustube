package dev.aladins.focustube.data.mapper

import dev.aladins.focustube.data.local.entity.HiddenChannelRow
import dev.aladins.focustube.domain.model.HiddenChannel
import dev.aladins.focustube.domain.model.Thumb
import kotlin.time.Instant

/** Stored feedback type: "UP" or "DOWN". */
fun Thumb.toStored(): String = name.uppercase()

/** "UP" / "DOWN" -> [Thumb]; anything else is ignored. */
fun String.toThumb(): Thumb? = Thumb.entries.firstOrNull { it.name.equals(this, ignoreCase = true) }

fun HiddenChannelRow.toDomain(): HiddenChannel = HiddenChannel(
    channelId = channelId,
    title = title,
    avatarUrl = avatarUrl,
    hiddenAt = Instant.fromEpochMilliseconds(at)
)
