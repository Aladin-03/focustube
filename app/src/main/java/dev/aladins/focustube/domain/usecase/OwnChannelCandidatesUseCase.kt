package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.repository.ChannelRepository
import javax.inject.Inject
import kotlin.time.Instant
import kotlinx.coroutines.flow.first

/**
 * The persona's own channels' saved uploads that fit its goal (current score at least [MIN_SCORE]),
 * best [MAX] by score: free candidates for For you and roadmaps. Their channels' country is not
 * checked (the persona follows them on purpose).
 */
class OwnChannelCandidatesUseCase @Inject constructor(private val channels: ChannelRepository) {
    suspend operator fun invoke(personaId: Long, goal: String): List<Candidate> {
        val subscribers = channels.observeFollowed(personaId).first().associate { it.id to it.subscriberCount }
        return channels.observeFeedCandidates(personaId, goal, since = Instant.DISTANT_FUTURE, minScore = MIN_SCORE)
            .first()
            .filter { it.relevance?.isCurrent == true }
            .sortedByDescending { it.relevance?.score }
            .take(MAX)
            .map { Candidate(it.video, subscribers[it.video.channelId], country = null, isOwnChannel = true) }
    }

    companion object {
        const val MIN_SCORE = 60
        const val MAX = 20
    }
}
