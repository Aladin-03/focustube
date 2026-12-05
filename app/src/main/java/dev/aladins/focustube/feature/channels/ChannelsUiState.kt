package dev.aladins.focustube.feature.channels

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Channel
import dev.aladins.focustube.domain.model.ChannelFeed
import dev.aladins.focustube.domain.model.QuotaStatus
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.usecase.FeedSyncStep
import dev.aladins.focustube.domain.usecase.LibraryMarks
import java.time.LocalDate
import kotlin.time.Instant

/** The two halves of My channels. */
enum class ChannelsTab { Feed, Channels }

/** A channel just removed from the persona, which Undo can put back. */
data class UnfollowUndo(val channel: Channel, val addedAt: Instant)

/** Everything My channels (08) shows, for the current persona. */
data class ChannelsUiState(
    val isLoading: Boolean = true,
    /** No YouTube key: the missing-key screen (19) replaces Feed and the Channels list, and + is hidden. */
    val missingKeys: List<ApiKey> = emptyList(),
    val personaName: String = "",
    val tab: ChannelsTab = ChannelsTab.Feed,
    /** The feed by section; watched and completed videos left out. */
    val feed: ChannelFeed = ChannelFeed(),
    /** Followed channels, by name. */
    val channels: List<Channel> = emptyList(),
    val lastCheckedAt: Instant? = null,
    val isChecking: Boolean = false,
    /** Loading older uploads or sorting by the goal right now (the status line says so). */
    val syncStep: FeedSyncStep? = null,
    val error: AppError? = null,
    val quota: QuotaStatus? = null,
    val marks: LibraryMarks = LibraryMarks(),
    val undo: UnfollowUndo? = null,
    /** A video just marked complete from the feed, which Undo brings back. */
    val completeUndo: Video? = null,
    val today: LocalDate = LocalDate.MIN
) {
    val isLimitReached: Boolean get() = quota?.isExhausted == true || error == AppError.QuotaExceeded

    val canCheck: Boolean get() = channels.isNotEmpty() && !isChecking && syncStep == null && !isLimitReached
}
