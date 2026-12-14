package dev.aladins.focustube.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.youtube.YouTubeDataSource
import dev.aladins.focustube.data.remote.youtube.dto.ChannelDto
import dev.aladins.focustube.data.remote.youtube.dto.ChannelStatistics
import dev.aladins.focustube.data.repository.DefaultCandidateRepository
import dev.aladins.focustube.data.repository.DefaultFeedbackRepository
import dev.aladins.focustube.data.repository.DefaultHiddenChannelRepository
import dev.aladins.focustube.data.repository.DefaultPicksRepository
import dev.aladins.focustube.data.repository.DefaultRoadmapRepository
import dev.aladins.focustube.data.repository.DefaultSearchRepository
import dev.aladins.focustube.data.settings.AppPreferences
import dev.aladins.focustube.data.settings.KeyStatus
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.usecase.ApplyNewVoiceQuotaUseCase
import dev.aladins.focustube.domain.usecase.BuildPicksListUseCase
import dev.aladins.focustube.domain.usecase.BuildRoadmapUseCase
import dev.aladins.focustube.domain.usecase.CheckBuildQuotaUseCase
import dev.aladins.focustube.domain.usecase.DeleteRoadmapUseCase
import dev.aladins.focustube.domain.usecase.FilterCandidatesUseCase
import dev.aladins.focustube.domain.usecase.JudgeContentUseCase
import dev.aladins.focustube.domain.usecase.ObserveHiddenForPersonaUseCase
import dev.aladins.focustube.domain.usecase.OwnChannelCandidatesUseCase
import dev.aladins.focustube.domain.usecase.OwnChannelMatchesUseCase
import dev.aladins.focustube.domain.usecase.ParseChaptersUseCase
import dev.aladins.focustube.domain.usecase.RefreshPicksUseCase
import dev.aladins.focustube.domain.usecase.SearchAiUseCase
import dev.aladins.focustube.domain.usecase.SetThumbUseCase
import dev.aladins.focustube.domain.usecase.TrimCaptionsUseCase
import java.io.File
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json

/**
 * For you over real repositories and use cases, with fake DAOs, the fake YouTube API (search
 * results "phrase-1-1-US-p1-0"...) and the fake OpenAI API answering the picks prompts. Persona 1
 * "Guitar" has a goal and regions US, GB; the OpenAI key is saved; the quota is untouched.
 *
 * By default every search video has its own channel "UC_<id>" with 50,000 subscribers (a small
 * creator); [bigChannels] makes the given videos' channels big (2M).
 */
class PicksTestRig(folder: File, scope: CoroutineScope, val clock: Clock = FixedClock) {
    val channelRig: ChannelTestRig =
        ChannelTestRig(
            api = FakeYouTubeApi(pageSize = 50, clock = clock),
            clock = clock,
            openAi = FakeOpenAiApi(FakeOpenAiApi.picks())
        )
    val api: FakeYouTubeApi get() = channelRig.api
    val openAi: FakeOpenAiApi get() = channelRig.openAi
    val personas = FakePersonaRepository(
        listOf(
            persona(1, "Guitar", goal = "Learn guitar").copy(regions = listOf(Region("US"), Region("GB"))),
            persona(2, "General")
        ),
        currentId = 1
    )
    val settings = FakeSettingsRepository().apply { openAiKey.value = "test-openai-key" }
    val quota = FakeQuotaRepository()
    val history = FakeHistoryRepository()
    val picksDao = FakePicksDao(channelRig.videoDao)
    val feedbackDao = FakeFeedbackDao(channelRig.videoDao)
    val hiddenDao = FakeHiddenChannelDao(channelRig.dao)
    private val json = Json { ignoreUnknownKeys = true }
    private val openAiSource = OpenAiDataSource(openAi, channelRig.store, json, KeyStatus())
    val preferences =
        AppPreferences(PreferenceDataStoreFactory.create(scope = scope) { File(folder, "picks.preferences_pb") })
    val picks =
        DefaultPicksRepository(
            picksDao,
            preferences,
            openAiSource,
            json,
            DirectTransactionRunner,
            clock
        )
    val candidates =
        DefaultCandidateRepository(
            YouTubeDataSource(api, json, KeyStatus()),
            channelRig.videoDao,
            channelRig.dao,
            DirectTransactionRunner,
            clock
        )
    val feedback = DefaultFeedbackRepository(feedbackDao, clock)
    val hiddenChannels = DefaultHiddenChannelRepository(hiddenDao, clock)
    val observeHidden = ObserveHiddenForPersonaUseCase(history, feedback, hiddenChannels)
    val setThumb = SetThumbUseCase(feedback)
    val buildList = BuildPicksListUseCase()
    val captions = FakeCaptionRepository()
    val contentScores = FakeContentScoreRepository()
    val judge = JudgeContentUseCase(captions, contentScores, TrimCaptionsUseCase(ParseChaptersUseCase()))
    val refresh = RefreshPicksUseCase(
        personas, settings,
        CheckBuildQuotaUseCase(
            quota
        ),
        OwnChannelCandidatesUseCase(channelRig.repository), candidates,
        picks, feedback, observeHidden,
        FilterCandidatesUseCase(), ApplyNewVoiceQuotaUseCase(), judge, buildList, clock, scope
    )

    val roadmapDao = FakeRoadmapDao(channelRig.videoDao)
    val roadmaps = DefaultRoadmapRepository(roadmapDao, preferences, openAiSource, DirectTransactionRunner, clock)
    val buildRoadmap = BuildRoadmapUseCase(
        personas, settings,
        CheckBuildQuotaUseCase(
            quota
        ),
        OwnChannelCandidatesUseCase(channelRig.repository), candidates,
        roadmaps, feedback, observeHidden, FilterCandidatesUseCase(), judge, clock, scope
    )
    val deleteRoadmap = DeleteRoadmapUseCase(roadmaps, scope)

    val searchDao = FakeSearchDao(channelRig.videoDao)
    val searches = DefaultSearchRepository(
        DirectTransactionRunner,
        searchDao,
        channelRig.videoDao,
        YouTubeDataSource(api, json, KeyStatus()),
        json,
        clock,
        preferences,
        openAiSource
    )
    val ownMatches = OwnChannelMatchesUseCase(channelRig.repository)
    val searchAi = SearchAiUseCase(
        personas, settings, CheckBuildQuotaUseCase(quota), candidates, searches, channelRig.repository, ownMatches,
        feedback, observeHidden, FilterCandidatesUseCase(), judge, clock, scope
    )

    /** OpenAI calls of the AI search prompt so far. */
    val searchRankCalls: Int get() = openAi.chatRequests.count { FakeOpenAiApi.isSearchRank(it) }

    /** OpenAI calls of the roadmap prompts so far. */
    val planCalls: Int get() = openAi.chatRequests.count { FakeOpenAiApi.isPlan(it) }
    val assignCalls: Int get() = openAi.chatRequests.count { FakeOpenAiApi.isAssign(it) }

    /** Big channels (2M subscribers) for these video ids; the rest stay small creators. */
    val bigChannels = mutableSetOf<String>()

    /** Channel countries by video id (null = the channel sets none). */
    val countries = mutableMapOf<String, String>()

    init {
        api.videoFor = { id ->
            FakeYouTubeApi.videoDto(id, isShort = false, publishedAt = clock.now()).let {
                it.copy(snippet = it.snippet.copy(channelId = "UC_$id", channelTitle = "Channel $id"))
            }
        }
        api.channelFor = { channelId ->
            val videoId = channelId.removePrefix("UC_")
            val subscribers = if (videoId in bigChannels) "2000000" else "50000"
            FakeYouTubeApi.channelDto(videoId, channelId).let {
                ChannelDto(
                    it.id,
                    it.snippet.copy(country = countries[videoId]),
                    ChannelStatistics(subscriberCount = subscribers, videoCount = "10"),
                    it.contentDetails
                )
            }
        }
    }

    /** OpenAI calls of each prompt so far. */
    val phraseCalls: Int get() = openAi.chatRequests.count { FakeOpenAiApi.isPhrases(it) }
    val rankCalls: Int get() = openAi.chatRequests.count { FakeOpenAiApi.isRank(it) }

    companion object {
        object FixedClock : Clock {
            override fun now() = Instant.parse("2026-11-30T12:00:00Z")
        }
    }
}
