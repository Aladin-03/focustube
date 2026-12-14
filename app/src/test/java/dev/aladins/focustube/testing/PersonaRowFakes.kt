package dev.aladins.focustube.testing

import dev.aladins.focustube.data.repository.PersonaRowDaos

/** Every fake DAO that holds a persona's own rows, for persona delete tests. */
class PersonaRowFakes {
    val videos = FakeVideoDao()
    val channels = FakeChannelDao(videos)
    val relevance = FakeRelevanceDao(channels)
    val search = FakeSearchDao(videos)
    val picks = FakePicksDao(videos)
    val feedback = FakeFeedbackDao(videos)
    val hiddenChannels = FakeHiddenChannelDao(channels)
    val roadmaps = FakeRoadmapDao(videos)
    val watchLater = FakeWatchLaterDao()
    val history = FakeHistoryDao(videos)
    val contentScores = FakeContentScoreDao()

    val daos =
        PersonaRowDaos(
            search,
            picks,
            roadmaps,
            channels,
            relevance,
            feedback,
            hiddenChannels,
            watchLater,
            history,
            contentScores
        )
}

/** Fakes with no rows, for tests that never delete. */
fun emptyRowDaos(): PersonaRowDaos = PersonaRowFakes().daos
