package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.format.normalizeText
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.repository.ChannelRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * AI search's free candidates: saved uploads of the persona's own channels whose title or
 * description contains every word of the query (normalised, punctuation ignored), newest first, at
 * most [MAX]. Works without a goal or scores; live and upcoming videos (length 0) are skipped and
 * the channels' country is not checked.
 */
class OwnChannelMatchesUseCase @Inject constructor(private val channels: ChannelRepository) {
    suspend operator fun invoke(personaId: Long, query: String): List<Candidate> {
        val words = words(query)
        if (words.isEmpty()) return emptyList()
        // SQL narrows by the longest word; every word is then checked here.
        val rows = channels.uploadsMentioning(personaId, words.maxBy { it.length }, NARROW_LIMIT)
        val subscribers = channels.observeFollowed(personaId).first().associate { it.id to it.subscriberCount }
        return rows.asSequence()
            .filter { it.durationSeconds > 0 }
            .filter { video ->
                words(video.title + " " + video.description).let { text ->
                    words.all { w -> text.any { it.contains(w) } }
                }
            }
            .take(MAX)
            .map { Candidate(it, subscribers[it.channelId], country = null, isOwnChannel = true) }
            .toList()
    }

    companion object {
        /** Own-channel matches added to an AI search at most. */
        const val MAX = 10

        /** Rows the database narrows to before every word is checked. */
        private const val NARROW_LIMIT = 200

        private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

        /** Lower-case words without punctuation: "Travis-picking!" -> [travis, picking]. */
        fun words(text: String): List<String> = normalizeText(text).split(NOT_WORD).filter { it.isNotBlank() }
    }
}
