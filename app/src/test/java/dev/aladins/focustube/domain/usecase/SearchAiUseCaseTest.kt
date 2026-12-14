package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ChannelQuery
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.SearchKey
import dev.aladins.focustube.domain.model.SearchMode
import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.testing.FakeContentScoreRepository
import dev.aladins.focustube.testing.FakeOpenAiApi
import dev.aladins.focustube.testing.PicksTestRig
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A whole AI search over real repositories with the fake YouTube and OpenAI APIs. */
class SearchAiUseCaseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.rig() = PicksTestRig(folder.root, backgroundScope)

    private val usGb = listOf(Region("US"), Region("GB"))

    private fun key(query: String, persona: Long = 1, regions: List<Region> = usGb) =
        SearchKey(persona, query, SearchMode.Ai, regions)

    private suspend fun PicksTestRig.saved(key: SearchKey) = searches.observe(key).first()

    @Test
    fun aSearchCostsTwoSearchesAndOneCall_savesUpTo15InterleavedWithReasonsAndLevels() = runTest {
        val rig = rig()
        assertEquals(AppResult.Success(Unit), rig.searchAi(key("travis picking"), refresh = false))
        // 2 searches (200) + 100 new ids: 2 videos.list + 2 channels.list.
        assertEquals(204L, rig.api.unitsSpent)
        assertEquals(listOf("US", "GB"), rig.api.searchedRegions)
        assertEquals(1, rig.searchRankCalls)
        val saved = rig.saved(key("travis picking"))!!
        assertEquals(15, saved.results.size)
        // The prompt got YouTube's order, region by region: US 0, GB 0, US 1...
        assertEquals(
            listOf("travis-picking-US-p1-0", "travis-picking-GB-p1-0", "travis-picking-US-p1-1"),
            saved.results.take(3).map { it.video.id }
        )
        // v1.1: all 20 ranked are judged (captions for the top 15, 3 groups), the best 15 kept.
        assertEquals("Judged travis-picking-US-p1-0", saved.results.first().reason)
        assertTrue(saved.results.all { it.contentChecked == true })
        assertEquals(listOf(8, 8, 4), rig.contentScores.calls.map { it.second.size })
        assertEquals(15, rig.captions.reads.single().second)
        assertEquals(Level.Intermediate, saved.results.first().level)
        assertTrue(saved.results.all { it.isNewVoice }) // 50K subscribers each
        assertEquals(rig.searches.goalHash("Learn guitar"), saved.goalHash)
    }

    @Test
    fun theSameSearchAgainSpendsNothing_refreshAsksAgain() = runTest {
        val rig = rig()
        rig.searchAi(key("travis picking"), refresh = false)
        val units = rig.api.unitsSpent
        assertEquals(
            AppResult.Success(Unit),
            rig.searchAi(key("  Travis   PICKING", regions = usGb.reversed()), refresh = false)
        )
        assertEquals(units, rig.api.unitsSpent)
        assertEquals(1, rig.searchRankCalls)
        rig.searchAi(key("travis picking"), refresh = true)
        assertEquals(2, rig.searchRankCalls)
    }

    @Test
    fun aGoalLessPersonaSearchesTooRankedByTheQueryAlone() = runTest {
        val rig = rig()
        assertEquals(AppResult.Success(Unit), rig.searchAi(key("sourdough starter", persona = 2), refresh = false))
        val prompt = rig.openAi.chatRequests.last { FakeOpenAiApi.isSearchRank(it) }.messages.last().content
        assertTrue(prompt.startsWith("Search: sourdough starter\nGoal: none\n"))
        assertFalse(prompt.contains("Liked"))
        assertNull(rig.saved(key("sourdough starter", persona = 2))!!.goalHash)
    }

    @Test
    fun ownChannelUploadsMatchingEveryWordAreAdded_andMarkedYours() = runTest {
        val rig = rig()
        // Fred's uploads belong to Fred's channel (the rig gives other videos a channel each).
        val base = rig.api.videoFor!!
        rig.api.videoFor = { id ->
            base(id)?.let {
                if (id.startsWith("fred-")) it.copy(snippet = it.snippet.copy(channelId = "UC_fred")) else it
            }
        }
        rig.channelRig.repository.find(ChannelQuery.Handle("fred"))
        rig.channelRig.repository.follow(1, "UC_fred")
        rig.searchAi(key("video fred"), refresh = false)
        val prompt = rig.openAi.chatRequests.last { FakeOpenAiApi.isSearchRank(it) }.messages.last().content
        val yours = prompt.lines().filter { it.contains(" | yours | ") }
        assertEquals(6, yours.size) // fred's 6 saved uploads all say "Video fred-uN"
        assertTrue(yours.all { it.contains("Video fred-u") })
    }

    @Test
    fun watchedAndHiddenVideosAreLeftOutOfARefresh() = runTest {
        val rig = rig()
        rig.searchAi(key("travis picking"), refresh = false)
        val first = rig.saved(key("travis picking"))!!.results.first().video
        rig.history.save(1, first.id, WatchProgress(400, 664, true), Instant.fromEpochMilliseconds(0))
        rig.searchAi(key("travis picking"), refresh = true)
        assertFalse(first.id in rig.saved(key("travis picking"))!!.results.map { it.video.id })
    }

    @Test
    fun aFailedRankKeepsTheOldResults_tryAgainCostsNoUnits_zeroMatchesSaveNothing() = runTest {
        val rig = rig()
        rig.searchAi(key("travis picking"), refresh = false)
        val before = rig.saved(key("travis picking"))
        val good = rig.openAi.answer
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isSearchRank(request)) "not json" else good(request) }
        assertEquals(AppResult.Failure(AppError.OpenAiBadResponse), rig.searchAi(key("travis picking"), refresh = true))
        assertEquals(before, rig.saved(key("travis picking")))
        val units = rig.api.unitsSpent

        rig.openAi.answer =
            { request -> if (FakeOpenAiApi.isSearchRank(request)) """{"items":[]}""" else good(request) }
        assertEquals(AppResult.Failure(AppError.NoResults), rig.searchAi(key("travis picking"), refresh = true))
        assertEquals(units, rig.api.unitsSpent) // Try again only ranked
        assertEquals(before, rig.saved(key("travis picking")))
        assertEquals(AppError.NoResults, rig.searchAi.observe(1).first().error)
    }

    @Test
    fun tooLittleQuotaOrNoKey_refusesBeforeSpendingAnything() = runTest {
        val rig = rig()
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 9_800)
        assertEquals(AppResult.Failure(AppError.NotEnoughQuota), rig.searchAi(key("travis picking"), refresh = false))
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 0)
        rig.settings.openAiKey.value = null
        assertEquals(AppResult.Failure(AppError.NoOpenAiKey), rig.searchAi(key("travis picking"), refresh = false))
        assertEquals(0L, rig.api.unitsSpent)
        assertEquals(0, rig.openAi.chatRequests.size)
    }

    @Test
    fun withMoreRegionsTheyTakeTurns_andANewRegionGoesFirst() = runTest {
        val rig = rig()
        val three = listOf(Region("US"), Region("GB"), Region("DE"))
        rig.searchAi(key("a", regions = three), refresh = false)
        assertEquals(listOf("US", "GB"), rig.api.searchedRegions)
        rig.searchAi(key("b", regions = three), refresh = false)
        assertEquals(listOf("DE", "US"), rig.api.searchedRegions.drop(2))
        rig.searchAi(key("c", regions = three + Region("IN")), refresh = false)
        assertEquals("IN", rig.api.searchedRegions[4])
    }

    @Test
    fun aRecentAiSearchKeepsAllItsRegions_notOnlyTheTwoSearched() = runTest {
        val rig = rig()
        val three = listOf(Region("US"), Region("GB"), Region("DE"))
        rig.searchAi(key("travis picking", regions = three), refresh = false)
        val recent = rig.searches.observeRecent(1, SearchMode.Ai).first().single()
        assertEquals(setOf("US", "GB", "DE"), recent.regions.map { it.code }.toSet())
    }

    @Test
    fun theRegionTurnMovesOnlyWhenResultsAreSaved_everyFailureLeavesIt() = runTest {
        val rig = rig()
        val three = listOf(Region("US"), Region("GB"), Region("DE"))
        rig.searchAi(key("a", regions = three), refresh = false)
        assertEquals(listOf("US", "GB"), rig.api.searchedRegions)
        fun nextTry() = rig.api.searchedRegions.takeLast(2)

        // Network: the next try searches DE, US again.
        rig.api.failWith = java.io.IOException("offline")
        assertEquals(AppResult.Failure(AppError.Network), rig.searchAi(key("b", regions = three), refresh = false))
        rig.api.failWith = null
        // Quota and no key fail before searching.
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 9_900)
        assertEquals(
            AppResult.Failure(AppError.NotEnoughQuota),
            rig.searchAi(key("b", regions = three), refresh = false)
        )
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 0)
        rig.settings.openAiKey.value = null
        assertEquals(AppResult.Failure(AppError.NoOpenAiKey), rig.searchAi(key("b", regions = three), refresh = false))
        rig.settings.openAiKey.value = "test-openai-key"

        // Bad JSON: searched DE, US; Try again ranks the same candidates (no new searches).
        val good = rig.openAi.answer
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isSearchRank(request)) "not json" else good(request) }
        rig.searchAi(key("b", regions = three), refresh = false)
        assertEquals(listOf("DE", "US"), nextTry())
        val searches = rig.api.searchCalls
        // Zero matches: Try again (0 units, same regions), nothing saved, turn unchanged.
        rig.openAi.answer =
            { request -> if (FakeOpenAiApi.isSearchRank(request)) """{"items":[]}""" else good(request) }
        assertEquals(AppResult.Failure(AppError.NoResults), rig.searchAi(key("b", regions = three), refresh = false))
        assertEquals(searches, rig.api.searchCalls)

        // Another query after all those failures still starts at DE; saving moves the turn on.
        rig.openAi.answer = good
        rig.searchAi(key("c", regions = three), refresh = false)
        assertEquals(listOf("DE", "US"), nextTry())
        rig.searchAi(key("d", regions = three), refresh = false)
        assertEquals(listOf("GB", "DE"), nextTry())
    }

    @Test
    fun judgingKeepsTheBest15_andVideosJudgedUnder40AreLeftOut() = runTest {
        val rig = rig()
        val poor = setOf("travis-picking-US-p1-0", "travis-picking-GB-p1-0", "travis-picking-US-p1-1")
        rig.contentScores.verdict = { _, input ->
            val id = input.candidate.video.id
            FakeContentScoreRepository.ok(id, fit = if (id in poor) 30 else 70)
        }
        rig.searchAi(key("travis picking"), refresh = false)

        val saved = rig.saved(key("travis picking"))!!
        assertEquals(15, saved.results.size)
        assertTrue(saved.results.none { it.video.id in poor })

        // Most of them poor: fewer than 15 is fine.
        rig.contentScores.verdict =
            { _, input ->
                FakeContentScoreRepository.ok(
                    input.candidate.video.id,
                    fit = if (input.candidate.video.id.last() in
                        "0123456"
                    ) {
                        30
                    } else {
                        70
                    }
                )
            }
        rig.searchAi(key("fingerstyle"), refresh = false)
        assertTrue(rig.saved(key("fingerstyle"))!!.results.size < 15)
    }

    @Test
    fun judgingFailing_keepsTheTitleRanking_top15_markedRankedByTitle() = runTest {
        val rig = rig()
        rig.contentScores.failWhen = { true }
        rig.searchAi(key("travis picking"), refresh = false)

        val saved = rig.saved(key("travis picking"))!!
        assertEquals(15, saved.results.size)
        assertEquals("Matches 1", saved.results.first().reason)
        assertTrue(saved.results.all { it.contentChecked == false })
    }

    @Test
    fun hindiUrduOnly_searchesAsTypedAndWrittenInHindi_dropsOtherLanguages_andIsSavedApartFromEnglish() = runTest {
        val rig = rig()
        val hindi = ContentLanguages.of(listOf(LanguageGroup.HI_UR))
        val hindiKey = key("guitar chords").copy(languages = hindi)
        // The judge hears English in every third result.
        var n = 0
        rig.contentScores.verdict = { _, input ->
            val lang = if (n++ % 3 == 0) listOf("en") else listOf("hi")
            FakeContentScoreRepository.ok(input.candidate.video.id).copy(languages = lang)
        }
        assertEquals(AppResult.Success(Unit), rig.searchAi(hindiKey, refresh = false))

        // The query as typed in India, and written in Hindi (1 OpenAI call) in Pakistan, with relevanceLanguage hi.
        assertEquals(listOf("IN", "PK"), rig.api.searchedRegions)
        assertEquals(listOf("hi", "hi"), rig.api.searchedLanguages)
        assertEquals(listOf("guitar chords", "guitar chords in 1"), rig.api.searchedQueries)
        assertEquals(1, rig.openAi.chatRequests.count { FakeOpenAiApi.isWriteQuery(it) })
        assertEquals(204L, rig.api.unitsSpent)
        val saved = rig.saved(hindiKey)!!
        assertTrue(saved.results.all { it.lang == "hi" })

        // English is another saved search; going back to Hindi · Urdu costs nothing.
        assertNull(rig.saved(key("guitar chords")))
        rig.searchAi(key("guitar chords"), refresh = false)
        // English only writes no query.
        assertEquals(1, rig.openAi.chatRequests.count { FakeOpenAiApi.isWriteQuery(it) })
        val units = rig.api.unitsSpent
        assertEquals(AppResult.Success(Unit), rig.searchAi(hindiKey, refresh = false))
        assertEquals(units, rig.api.unitsSpent)
    }

    @Test
    fun whenWritingTheQueryFails_theSearchRunsAsTypedOnly() = runTest {
        val rig = rig()
        val good = rig.openAi.answer
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isWriteQuery(request)) "not json" else good(request) }
        rig.contentScores.verdict = { _, input ->
            FakeContentScoreRepository.ok(input.candidate.video.id).copy(languages = listOf("hi"))
        }
        val hindiKey = key("guitar chords").copy(languages = ContentLanguages.of(listOf(LanguageGroup.HI_UR)))
        assertEquals(AppResult.Success(Unit), rig.searchAi(hindiKey, refresh = false))
        assertEquals(listOf("IN"), rig.api.searchedRegions)
    }
}
