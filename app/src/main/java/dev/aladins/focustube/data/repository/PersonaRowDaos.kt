package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.dao.ChannelDao
import dev.aladins.focustube.data.local.dao.ContentScoreDao
import dev.aladins.focustube.data.local.dao.FeedbackDao
import dev.aladins.focustube.data.local.dao.HiddenChannelDao
import dev.aladins.focustube.data.local.dao.HistoryDao
import dev.aladins.focustube.data.local.dao.PicksDao
import dev.aladins.focustube.data.local.dao.RelevanceDao
import dev.aladins.focustube.data.local.dao.RoadmapDao
import dev.aladins.focustube.data.local.dao.SearchDao
import dev.aladins.focustube.data.local.dao.WatchLaterDao
import javax.inject.Inject

/** The DAOs of every table that holds a persona's own rows, for [DefaultPersonaRepository.delete]. */
class PersonaRowDaos @Inject constructor(
    val search: SearchDao,
    val picks: PicksDao,
    val roadmaps: RoadmapDao,
    val channels: ChannelDao,
    val relevance: RelevanceDao,
    val feedback: FeedbackDao,
    val hiddenChannels: HiddenChannelDao,
    val watchLater: WatchLaterDao,
    val history: HistoryDao,
    val contentScores: ContentScoreDao
)
