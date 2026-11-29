package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.repository.ChannelRepository
import javax.inject.Inject

/**
 * Adds a channel to one persona's channel list (Add channel, channel page). Other personas are
 * never touched. Its first uploads are saved straight away; its back catalog and (for a goal
 * persona with a key) the scoring follow in the background.
 */
class FollowChannelUseCase @Inject constructor(
    private val channels: ChannelRepository,
    private val sync: SyncChannelFeedUseCase
) {
    suspend operator fun invoke(personaId: Long, channelId: String): AppResult<Unit> {
        val result = channels.follow(personaId, channelId)
        if (result is AppResult.Success) sync.launch(personaId)
        return result
    }
}
