package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.LanguageView
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.testing.FakeContentScoreRepository
import dev.aladins.focustube.testing.FakeOpenAiApi
import dev.aladins.focustube.testing.PicksTestRig
import dev.aladins.focustube.testing.video
import java.io.IOException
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

/** A whole Refresh over real repositories with the fake YouTube and OpenAI APIs. */
class RefreshPicksUseCaseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.rig() = PicksTestRig(folder.root, backgroundScope)

    private suspend fun PicksTestRig.latestIds() = picks.observeLatest(1).first()?.picks?.map { it.video.id }.orEmpty()

    @Test
    fun aRefreshCostsAbout408UnitsAndTwoOpenAiCalls_andSaves36PicksInThreePages() = runTest {
        val rig = rig()
        assertEquals(AppResult.Success(Unit), rig.refresh(1))

        // 4 searches (400) + 200 new ids: 4 videos.list + 4 channels.list (each video has its own channel).
        assertEquals(4, rig.api.searchCalls)
        assertEquals(408L, rig.api.unitsSpent)
        assertEquals(1, rig.phraseCalls)
        assertEquals(1, rig.rankCalls)
        assertEquals(listOf("US", "GB", "US", "GB"), rig.api.searchedRegions)

        val batch = rig.picks.observeLatest(1).first()!!
        assertEquals(36, batch.picks.size)
        assertEquals(listOf(0, 1, 2), batch.picks.map { it.page }.distinct())
        assertEquals(listOf("phrase 1 1", "phrase 1 2", "phrase 1 3", "phrase 1 4"), batch.phrases)
        assertEquals(rig.picks.goalHash("Learn guitar"), batch.goalHash)
        assertEquals(listOf(Region("US"), Region("GB")), batch.regions)
        // v1.1: the first 16 are judged by their content (captions for 12, in 2 groups); the rest wait for Show more.
        assertEquals("Judged ${batch.picks.first().video.id}", batch.picks.first().reason)
        assertEquals(16, batch.picks.count { it.contentChecked == true })
        assertEquals(20, batch.picks.count { it.contentChecked == null })
        assertEquals(2, rig.contentScores.calls.size)
        assertEquals(12, rig.captions.reads.single().second)

        // Reopening (reading the batch) spends nothing more.
        rig.picks.observeLatest(1).first()
        assertEquals(408L, rig.api.unitsSpent)
        assertEquals(2, rig.openAi.chatRequests.size)
    }

    @Test
    fun aboutThreeNewVoicePerPage_whenMostChannelsAreBig() = runTest {
        val rig = rig()
        // About 3 in 10 search videos are from small creators (ids ending in 0, 4 or 7).
        rig.api.videoFor.let { base ->
            rig.api.videoFor = { id -> base!!(id).also { if (id.last() !in "047") rig.bigChannels += id } }
        }
        rig.refresh(1)
        val batch = rig.picks.observeLatest(1).first()!!
        for (page in 0..2) {
            val onPage = batch.picks.filter { it.page == page }
            assertTrue("page $page: ${onPage.count { it.isNewVoice }}", onPage.count { it.isNewVoice } >= 3)
        }
    }

    @Test
    fun theNextRefreshWritesNewPhrasesFromThePreviousOnes_andRecentPicksGoToTheBack() = runTest {
        val rig = rig()
        rig.refresh(1)
        val first = rig.latestIds()
        rig.refresh(1)
        val phrasesPrompt = rig.openAi.chatRequests.filter {
            FakeOpenAiApi.isPhrases(it)
        }.last().messages.last().content
        assertTrue(phrasesPrompt.contains("Previous phrases: phrase 1 1; phrase 1 2; phrase 1 3; phrase 1 4"))
        val second = rig.picks.observeLatest(1).first()!!
        assertEquals("phrase 2 1", second.phrases.first())
        // New searches found new videos, so nothing from the first batch needed to come back.
        assertTrue(second.picks.none { it.video.id in first })
    }

    @Test
    fun watchedCompletedThumbedDownAndHiddenChannelsNeverComeBack() = runTest {
        val rig = rig()
        // The second Refresh searches with "phrase 2 n", so make it find the same videos again.
        rig.openAi.answer = FakeOpenAiApi.picks(phrases = { listOf("same 1", "same 2", "same 3", "same 4") })
        rig.refresh(1)
        val ids = rig.latestIds()
        rig.history.save(1, ids[0], WatchProgress(400, 664, true), Instant.fromEpochMilliseconds(0))
        rig.history.markComplete(1, ids[1], 664, Instant.fromEpochMilliseconds(0))
        rig.setThumb(1, video(ids[2]).copy(channelId = "UC_${ids[2]}"), Thumb.Down)
        rig.hiddenChannels.hide(1, "UC_${ids[3]}")
        rig.refresh(1)
        val again = rig.latestIds()
        assertTrue(again.isNotEmpty())
        assertTrue(ids.take(4).none { it in again })
    }

    @Test
    fun channelsSetToAnotherCountryAreLeftOut() = runTest {
        val rig = rig()
        rig.countries["phrase-1-1-US-p1-0"] = "FR"
        rig.countries["phrase-1-1-US-p1-1"] = "GB"
        rig.refresh(1)
        val ranked = rig.openAi.chatRequests.last { FakeOpenAiApi.isRank(it) }.messages.last().content
        assertFalse(ranked.contains("phrase-1-1-US-p1-0 |"))
        assertTrue(ranked.contains("phrase-1-1-US-p1-1 |"))
    }

    @Test
    fun theRankPromptGetsAtMost60Candidates_withSubscribersAndTheFeedback() = runTest {
        val rig = rig()
        rig.refresh(1)
        val liked = rig.latestIds().first()
        rig.setThumb(1, rig.picks.observeLatest(1).first()!!.picks.first().video, Thumb.Up)
        rig.refresh(1)
        val prompt = rig.openAi.chatRequests.last { FakeOpenAiApi.isRank(it) }.messages.last().content
        assertEquals(60, prompt.lines().count { Regex("""\d+\. .*""").matches(it) })
        assertTrue(prompt.contains("| 50K |"))
        assertTrue(prompt.contains("Liked (title | channel):\n- Video $liked | Channel $liked"))
        assertTrue(
            rig.openAi.chatRequests.last {
                FakeOpenAiApi.isRank(it)
            }.messages.first().content.contains("don't favour big channels")
        )
    }

    @Test
    fun noKeyOrTooLittleQuota_refusesBeforeSpendingAnything() = runTest {
        val rig = rig()
        rig.settings.openAiKey.value = null
        assertEquals(AppResult.Failure(AppError.NoOpenAiKey), rig.refresh(1))

        rig.settings.openAiKey.value = "test-openai-key"
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 9_590)
        assertEquals(AppResult.Failure(AppError.NotEnoughQuota), rig.refresh(1))
        rig.quota.exhaust()
        assertEquals(AppResult.Failure(AppError.QuotaExceeded), rig.refresh(1))

        assertEquals(0L, rig.api.unitsSpent)
        assertEquals(0, rig.openAi.chatRequests.size)
        assertNull(rig.picks.observeLatest(1).first())
        assertEquals(AppError.QuotaExceeded, rig.refresh.observe(1).first().error)
    }

    @Test
    fun aFailedRankKeepsTheOldBatch_andTryAgainOnlyRanks() = runTest {
        val rig = rig()
        rig.refresh(1)
        val old = rig.latestIds()
        val good = rig.openAi.answer
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isRank(request)) "not json" else good(request) }

        assertEquals(AppResult.Failure(AppError.OpenAiBadResponse), rig.refresh(1))
        assertEquals(old, rig.latestIds())
        val units = rig.api.unitsSpent
        val phraseCalls = rig.phraseCalls

        rig.openAi.answer = good
        assertEquals(AppResult.Success(Unit), rig.refresh(1))
        assertEquals(units, rig.api.unitsSpent) // 0 units
        assertEquals(phraseCalls, rig.phraseCalls) // no new phrases
        assertTrue(rig.latestIds() != old)
    }

    @Test
    fun aGoalOrRegionChangeAfterAFailedRankDoesAFullRefresh() = runTest {
        val rig = rig()
        val good = rig.openAi.answer
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isRank(request)) "not json" else good(request) }
        rig.refresh(1)
        rig.openAi.answer = good
        rig.personas.setRegions(1, listOf(Region("DE")))
        val units = rig.api.unitsSpent
        assertEquals(AppResult.Success(Unit), rig.refresh(1))
        assertEquals(units + 408, rig.api.unitsSpent)
        assertEquals(listOf(Region("DE")), rig.picks.observeLatest(1).first()!!.regions)
    }

    @Test
    fun withMoreRegionsThanSearches_regionsTakeTurns_andANewRegionGoesFirst() = runTest {
        val rig = rig()
        val six = listOf("US", "GB", "DE", "FR", "ES", "IT").map(::Region)
        rig.personas.setRegions(1, six)
        rig.refresh(1)
        assertEquals(listOf("US", "GB", "DE", "FR"), rig.api.searchedRegions)
        rig.refresh(1)
        assertEquals(listOf("ES", "IT", "US", "GB"), rig.api.searchedRegions.drop(4))
        rig.personas.setRegions(1, six + Region("IN"))
        rig.refresh(1)
        assertEquals(listOf("IN", "DE", "FR", "ES"), rig.api.searchedRegions.drop(8))
    }

    @Test
    fun theRegionTurnMovesOnlyWhenABatchIsSaved_everyFailureLeavesIt() = runTest {
        val rig = rig()
        val six = listOf("US", "GB", "DE", "FR", "ES", "IT").map(::Region)
        rig.personas.setRegions(1, six)
        rig.refresh(1)
        assertEquals(listOf("US", "GB", "DE", "FR"), rig.api.searchedRegions)
        val good = rig.openAi.answer

        // Phrases unreadable (before any search).
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isPhrases(request)) "not json" else good(request) }
        assertEquals(AppResult.Failure(AppError.OpenAiBadResponse), rig.refresh(1))
        rig.openAi.answer = good
        // Offline during the searches.
        rig.api.failWith = IOException("offline")
        assertEquals(AppResult.Failure(AppError.Network), rig.refresh(1))
        rig.api.failWith = null
        // Offline while fetching the details (after the searches ran).
        val base = rig.api.videoFor
        rig.api.videoFor = { throw IOException("offline") }
        assertEquals(AppResult.Failure(AppError.Network), rig.refresh(1))
        rig.api.videoFor = base
        // Too little quota, and no key: refused before searching.
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 9_590)
        assertEquals(AppResult.Failure(AppError.NotEnoughQuota), rig.refresh(1))
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 0)
        rig.settings.openAiKey.value = null
        assertEquals(AppResult.Failure(AppError.NoOpenAiKey), rig.refresh(1))
        rig.settings.openAiKey.value = "test-openai-key"
        // Ranking unreadable after a full search: the next full Refresh still starts at ES.
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isRank(request)) "not json" else good(request) }
        assertEquals(AppResult.Failure(AppError.OpenAiBadResponse), rig.refresh(1))
        assertEquals(listOf("ES", "IT", "US", "GB"), rig.api.searchedRegions.takeLast(4))
        val searches = rig.api.searchCalls

        // Try again only ranks (no searches) and saves: the turn moves on once.
        rig.openAi.answer = good
        assertEquals(AppResult.Success(Unit), rig.refresh(1))
        assertEquals(searches, rig.api.searchCalls)
        rig.refresh(1)
        assertEquals(listOf("DE", "FR", "ES", "IT"), rig.api.searchedRegions.takeLast(4))
    }

    @Test
    fun aNetworkErrorMidwaySavesNothing() = runTest {
        val rig = rig()
        rig.refresh(1)
        val old = rig.latestIds()
        rig.api.failWith = IOException("offline")
        assertEquals(AppResult.Failure(AppError.Network), rig.refresh(1))
        assertEquals(old, rig.latestIds())
    }

    @Test
    fun onlyTheThreeNewestBatchesAreKept() = runTest {
        val rig = rig()
        repeat(4) { rig.refresh(1) }
        assertEquals(3, rig.picksDao.batches.value.size)
    }

    @Test
    fun theJudgedOrderMakesThePages_theRestLeadPage2_andVideosJudgedUnder40LeaveTheBatch() = runTest {
        val rig = rig()
        // Fit falls with the id's last digit; ids ending in 9 are judged under 40.
        rig.contentScores.verdict = { _, input ->
            val d = input.candidate.video.id.last().digitToInt()
            FakeContentScoreRepository.ok(input.candidate.video.id, fit = if (d == 9) 10 else 90 - d * 5)
        }
        rig.refresh(1)

        val judgedInTitleOrder = rig.contentScores.calls.flatMap { call -> call.second.map { it.candidate.video.id } }
        val fit = { id: String -> id.last().digitToInt().let { if (it == 9) 10 else 90 - it * 5 } }
        val expected = judgedInTitleOrder.filter { fit(it) >= 40 }.sortedByDescending(fit)
        val batch = rig.picks.observeLatest(1).first()!!
        val byPage = batch.picks.sortedBy { it.rank }
        assertEquals(expected.take(12), byPage.filter { it.page == 0 }.map { it.video.id })
        assertEquals(expected.drop(12), byPage.filter { it.page == 1 }.take(expected.size - 12).map { it.video.id })
        val dropped = judgedInTitleOrder.filter { fit(it) < 40 }
        assertTrue(dropped.isNotEmpty())
        assertTrue(batch.picks.none { it.video.id in dropped })
        assertEquals(36 - dropped.size, batch.picks.size)
    }

    @Test
    fun showMore_judgesTheNextPage_keepsSeenPagesAsTheyWere_andSpendsNoUnits() = runTest {
        val rig = rig()
        rig.refresh(1)
        val before = rig.picks.observeLatest(1).first()!!
        val page1 = before.picks.filter { it.page == 0 }
        val units = rig.api.unitsSpent
        val openAiCalls = rig.openAi.chatRequests.size
        // One of the next page's unjudged picks turns out to be a poor fit.
        val poor = before.picks.filter { it.contentChecked == null }.minBy { it.rank }.video.id
        rig.contentScores.verdict = { _, input ->
            val id = input.candidate.video.id
            FakeContentScoreRepository.ok(id, fit = if (id == poor) 20 else 70)
        }

        rig.refresh.showMore(1, before.id)

        val after = rig.picks.observeLatest(1).first()!!
        assertEquals(page1, after.picks.filter { it.page == 0 })
        assertEquals(2, rig.picks.observePagesShown(1, before.id).first())
        assertTrue(after.picks.filter { it.page == 1 }.all { it.contentChecked == true })
        assertTrue(after.picks.none { it.video.id == poor })
        // 0 units, no YouTube or picks prompts; the 4 judged at Refresh reuse their scores: 12 new in 2 groups.
        assertEquals(units, rig.api.unitsSpent)
        assertEquals(openAiCalls, rig.openAi.chatRequests.size)
        assertEquals(listOf(8, 8, 8, 4), rig.contentScores.calls.map { it.second.size })
        assertEquals(12, rig.captions.reads.last().second)
    }

    @Test
    fun captionsPaused_orJudgingFailing_neverFailARefresh() = runTest {
        val rig = rig()
        rig.captions.paused = true
        rig.contentScores.failWhen = { true }

        assertEquals(AppResult.Success(Unit), rig.refresh(1))

        val batch = rig.picks.observeLatest(1).first()!!
        assertEquals(36, batch.picks.size)
        assertEquals(16, batch.picks.count { it.contentChecked == false })
        assertEquals("Fits 1", batch.picks.minBy { it.rank }.reason)
    }

    @Test
    fun englishAndHindiUrdu_sharesTheSearches_searchesIndiaAndPakistanForThisBuildOnly_andSavesPerChoice() = runTest {
        val rig = rig()
        val both = ContentLanguages.of(listOf(LanguageGroup.ENGLISH, LanguageGroup.HI_UR))
        rig.personas.setLanguages(1, LanguageView.Picks, both)
        assertEquals(AppResult.Success(Unit), rig.refresh(1))

        // Still 4 searches (about 408 units): 2 English in the persona's regions, 2 Hindi · Urdu in IN and PK.
        assertEquals(listOf("US", "IN", "GB", "PK"), rig.api.searchedRegions)
        assertEquals(listOf("en", "hi", "en", "hi"), rig.api.searchedLanguages)
        assertEquals(408L, rig.api.unitsSpent)
        // The phrase prompt was told each phrase's language.
        val phrases = rig.openAi.chatRequests.first { FakeOpenAiApi.isPhrases(it) }
        assertTrue(phrases.messages.last().content.contains("Phrase languages: 1 English; 2 Hindi or Urdu"))
        // The persona's regions are unchanged.
        assertEquals(listOf(Region("US"), Region("GB")), rig.personas.observe(1).first()!!.regions)

        // Saved for this choice only: English has no batch, and the judged picks carry their tag.
        val batch = rig.picks.observeLatest(1, both).first()!!
        assertEquals(both, batch.languages)
        assertNull(rig.picks.observeLatest(1, ContentLanguages.ENGLISH).first())
        assertTrue(batch.picks.filter { it.contentChecked == true }.all { it.lang == "en" })
    }

    @Test
    fun englishOnlySendsNoRelevanceLanguage() = runTest {
        val rig = rig()
        rig.refresh(1)
        assertEquals(List(4) { null }, rig.api.searchedLanguages)
    }

    @Test
    fun aThinRefreshIsToppedUpTo12WithTheBestWeakFits_neverClickbait() = runTest {
        val rig = rig()
        // Of the 16 judged: 5 pass, 3 are clickbait, 8 are weak fits (fit 10 to 38, rising).
        var n = 0
        val clickbait = mutableSetOf<String>()
        rig.contentScores.verdict = { _, input ->
            val id = input.candidate.video.id
            val i = n++
            when {
                i < 5 -> FakeContentScoreRepository.ok(id, fit = 80)
                i < 8 -> FakeContentScoreRepository.ok(id, fit = 90, delivers = 10).also { clickbait += id }
                else -> FakeContentScoreRepository.ok(id, fit = 10 + (i - 8) * 4)
            }
        }
        rig.refresh(1)

        val batch = rig.picks.observeLatest(1).first()!!
        val page1 = batch.picks.filter { it.page == 0 }
        assertEquals(12, page1.size)
        assertTrue(page1.all { it.contentChecked == true })
        // No clickbait anywhere; the top-ups are the best 7 weak fits, after the 5 that passed.
        assertTrue(batch.picks.none { it.video.id in clickbait })
        val weakScores = page1.drop(5).map { p ->
            rig.contentScores.saved.values.first { it.videoId == p.video.id }.fit
        }
        assertEquals(weakScores.sortedDescending(), weakScores)
        assertEquals(7, weakScores.size)
        assertTrue(weakScores.all { it < 40 })
    }
}
