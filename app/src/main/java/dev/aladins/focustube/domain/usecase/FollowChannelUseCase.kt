package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.repository.ChannelRepository
import javax.inject.Inject

/**
 * Adds a channel to one persona's channel list (Add channel, channel page). Other personas are
 * never touched.
 */
class FollowChannelUseCase @Inject constructor(private val channels: ChannelRepository) {
    suspend operator fun invoke(personaId: Long, channelId: String): AppResult<Unit> =
        channels.follow(personaId, channelId)
}
