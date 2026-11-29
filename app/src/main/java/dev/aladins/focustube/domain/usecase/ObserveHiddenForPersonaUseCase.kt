package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.HiddenSet
import dev.aladins.focustube.domain.repository.FeedbackRepository
import dev.aladins.focustube.domain.repository.HiddenChannelRepository
import dev.aladins.focustube.domain.repository.HistoryRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * A persona's [HiddenSet] as one flow: watched or completed (History), thumbs down, and hidden
 * channels. It changes the moment any of them does, so lists drop videos while open. For you, the
 * roadmap and AI search all use it, each with its own [dev.aladins.focustube.domain.model.HideRule].
 */
class ObserveHiddenForPersonaUseCase @Inject constructor(
    private val history: HistoryRepository,
    private val feedback: FeedbackRepository,
    private val hiddenChannels: HiddenChannelRepository
) {
    operator fun invoke(personaId: Long): Flow<HiddenSet> = combine(
        history.observeHiddenIds(personaId),
        feedback.observeThumbsDown(personaId),
        hiddenChannels.observeIds(personaId),
        ::HiddenSet
    ).distinctUntilChanged()
}
