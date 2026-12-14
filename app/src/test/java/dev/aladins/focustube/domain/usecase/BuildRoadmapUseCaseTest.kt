package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.StageName
import dev.aladins.focustube.domain.model.Thumb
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A whole roadmap build over real repositories with the fake YouTube and OpenAI APIs. */
class BuildRoadmapUseCaseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.rig() = PicksTestRig(folder.root, backgroundScope)

    private val usGb = listOf(Region("US"), Region("GB"))

    private suspend fun PicksTestRig.build(
        topic: String = "Learn guitar",
        regions: List<Region> = usGb,
        id: Long? = null
    ) = (buildRoadmap(1, topic, regions, id) as AppResult.Success).value

    @Test
    fun buildsStagesInOrder_eachWithItsOwnVideos_for306UnitsAndTwoCalls() = runTest {
        val rig = rig()
        val id = rig.build()
        val roadmap = rig.roadmaps.observe(id).first()!!
        assertEquals(
            listOf(StageName.Beginner, StageName.Intermediate, StageName.Advanced),
            roadmap.stages.map {
                it.name
            }
        )
        assertTrue(roadmap.stages.all { it.videos.size == 4 })
        val ids = roadmap.stages.flatMap { s -> s.videos.map { it.video.id } }
        assertEquals(ids.size, ids.toSet().size) // no video in two stages
        assertTrue(roadmap.stages.first().videos.all { it.video.id.startsWith("learn-guitar-beginner") })
        assertTrue(roadmap.stages.flatMap { it.videos }.all { it.isNewVoice }) // 50K subscribers each
        // 3 searches (300) + 150 ids: 3 videos.list + 3 channels.list.
        assertEquals(306L, rig.api.unitsSpent)
        assertEquals(1, rig.planCalls)
        assertEquals(1, rig.assignCalls)
        assertEquals(listOf("US", "GB", "US"), rig.api.searchedRegions)
        // v1.1: each stage judged against itself (one call per stage), captions for the top 4 of each.
        val first = roadmap.stages.first().videos.first()
        assertEquals("Judged ${first.video.id}", first.reason)
        assertTrue(roadmap.stages.flatMap { it.videos }.all { it.contentChecked == true })
        assertEquals(3, rig.contentScores.calls.size)
        assertEquals(12, rig.captions.reads.single().second)
    }

    @Test
    fun theSameTopicOpensTheSavedRoadmap_spendingNothing() = runTest {
        val rig = rig()
        val id = rig.build("Learn guitar")
        val units = rig.api.unitsSpent
        val calls = rig.openAi.chatRequests.size
        assertEquals(id, rig.build("  learn   GUITAR ", regions = listOf(Region("IN"))))
        assertEquals(units, rig.api.unitsSpent)
        assertEquals(calls, rig.openAi.chatRequests.size)
        assertEquals(1, rig.roadmaps.observeSummaries(1).first().size)
    }

    @Test
    fun aRebuildWithANewRegionSearchesItFirst_thenRegionsTakeTurns() = runTest {
        val rig = rig()
        val three = listOf(Region("US"), Region("GB"), Region("DE"), Region("FR"))
        val id = rig.build(regions = three)
        assertEquals(listOf("US", "GB", "DE"), rig.api.searchedRegions)
        rig.build(regions = three + Region("IN"), id = id)
        assertEquals(listOf("IN", "FR", "US"), rig.api.searchedRegions.drop(3))
        assertEquals(three + Region("IN"), rig.roadmaps.observe(id).first()!!.regions)
    }

    @Test
    fun watchedAndCompletedStay_thumbsDownAndHiddenChannelsGo_onRefresh() = runTest {
        val rig = rig()
        // One region, so the rebuild's searches find the same videos again.
        val us = listOf(Region("US"))
        val id = rig.build(regions = us)
        val first = rig.roadmaps.observe(id).first()!!.stages.first().videos.map { it.video }
        rig.history.save(1, first[0].id, WatchProgress(400, 664, true), Instant.fromEpochMilliseconds(0))
        rig.history.markComplete(1, first[1].id, 664, Instant.fromEpochMilliseconds(0))
        rig.setThumb(1, first[2], Thumb.Down)
        rig.hiddenChannels.hide(1, first[3].channelId)
        rig.build(regions = us, id = id)
        val again = rig.roadmaps.observe(id).first()!!.stages.first().videos.map { it.video.id }
        assertTrue(first[0].id in again)
        assertTrue(first[1].id in again)
        assertFalse(first[2].id in again)
        assertFalse(first[3].id in again)
    }

    @Test
    fun refreshKeepsDoneTicksForStagesWithTheSameName_andTheyStayCollapsed() = runTest {
        val rig = rig()
        val id = rig.build()
        rig.roadmaps.setStageDone(id, StageName.Beginner, 0, done = true)
        assertEquals(setOf(StageName.Beginner), rig.roadmaps.observeCollapsed(id).first())
        // The new plan drops Beginner's neighbour Intermediate for Intro: Beginner keeps its tick.
        rig.openAi.answer = { request ->
            if (FakeOpenAiApi.isPlan(request)) {
                """{"stages":[{"name":"Intro","learn":"a","search":"intro"},""" +
                    """{"name":"Beginner","learn":"b","search":"basics"},""" +
                    """{"name":"Advanced","learn":"c","search":"advanced"}]}"""
            } else {
                FakeOpenAiApi.picks()(request)
            }
        }
        rig.build(id = id)
        val stages = rig.roadmaps.observe(id).first()!!.stages
        assertEquals(listOf(StageName.Intro, StageName.Beginner, StageName.Advanced), stages.map { it.name })
        assertEquals(listOf(false, true, false), stages.map { it.isDone })
        assertEquals(setOf(StageName.Beginner), rig.roadmaps.observeCollapsed(id).first())
    }

    @Test
    fun aFailedAssignKeepsTheOldRoadmap_andTryAgainCostsNoUnits() = runTest {
        val rig = rig()
        val id = rig.build()
        val before = rig.roadmaps.observe(id).first()
        val good = rig.openAi.answer
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isAssign(request)) "not json" else good(request) }
        assertEquals(AppResult.Failure(AppError.OpenAiBadResponse), rig.buildRoadmap(1, "Learn guitar", usGb, id))
        assertEquals(before, rig.roadmaps.observe(id).first())
        val units = rig.api.unitsSpent
        val plans = rig.planCalls
        rig.openAi.answer = good
        assertEquals(AppResult.Success(id), rig.buildRoadmap(1, "Learn guitar", usGb, id))
        assertEquals(units, rig.api.unitsSpent)
        assertEquals(plans, rig.planCalls)
        assertEquals(null, rig.buildRoadmap.observe(1).first().error)
    }

    /** OpenAI plans only [names] (each searching "<topic> <stage>"); other calls answer as usual. */
    private fun PicksTestRig.planOnly(vararg names: String) {
        val good = openAi.answer
        openAi.answer = { request ->
            if (FakeOpenAiApi.isPlan(request)) {
                val stages = names.joinToString(",") { """{"name":"$it","learn":"Learn $it","search":"licks $it"}""" }
                """{"stages":[$stages]}"""
            } else {
                good(request)
            }
        }
    }

    @Test
    fun aTwoStagePlanBuilds_withTwoSearches() = runTest {
        val rig = rig()
        rig.planOnly("Beginner", "Intermediate")
        val id = rig.build("Learn blues guitar licks. Beginner.")
        val roadmap = rig.roadmaps.observe(id).first()!!
        assertEquals(listOf(StageName.Beginner, StageName.Intermediate), roadmap.stages.map { it.name })
        assertEquals(2, rig.api.searchCalls)
        assertEquals(1, rig.planCalls)
    }

    @Test
    fun oneUsableStage_isTooFewStages_notABadAnswer_andSavesNothing() = runTest {
        val rig = rig()
        rig.planOnly("Beginner", "Beginner", "Expert") // a repeat and an unknown name don't count
        assertEquals(AppResult.Failure(AppError.TooFewStages), rig.buildRoadmap(1, "Learn guitar", usGb))
        assertEquals(2, rig.planCalls) // asked once more first
        assertEquals(0L, rig.api.unitsSpent)
        assertEquals(AppError.TooFewStages, rig.buildRoadmap.observe(1).first().error)
        assertTrue(rig.roadmaps.observeSummaries(1).first().isEmpty())
    }

    @Test
    fun anUnreadablePlanIsStillABadAnswer() = runTest {
        val rig = rig()
        val good = rig.openAi.answer
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isPlan(request)) "not json" else good(request) }
        assertEquals(AppResult.Failure(AppError.OpenAiBadResponse), rig.buildRoadmap(1, "Learn guitar", usGb))
    }

    @Test
    fun thePlanPromptStartsAtTheNamedLevel() {
        val system = dev.aladins.focustube.data.remote.openai.prompts.PlanRoadmapPrompt.SYSTEM
        assertTrue(system.contains("2 to 5 stages"))
        assertTrue(system.contains("If the topic or goal names the learner's level, start at that level"))
        assertEquals(3, dev.aladins.focustube.data.remote.openai.prompts.PlanRoadmapPrompt.VERSION)
    }

    @Test
    fun tooLittleQuotaOrNoKey_refusesBeforeSpendingAnything() = runTest {
        val rig = rig()
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 9_500)
        assertEquals(AppResult.Failure(AppError.NotEnoughQuota), rig.buildRoadmap(1, "Learn guitar", usGb))
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 0)
        rig.settings.openAiKey.value = null
        assertEquals(AppResult.Failure(AppError.NoOpenAiKey), rig.buildRoadmap(1, "Learn guitar", usGb))
        assertEquals(0L, rig.api.unitsSpent)
        assertEquals(0, rig.openAi.chatRequests.size)
        assertEquals(AppError.NoOpenAiKey, rig.buildRoadmap.observe(1).first().error)
    }

    @Test
    fun deleteWaitsForUndo_thenDeletesForReal() = runTest {
        val rig = rig()
        val id = rig.build()
        rig.deleteRoadmap.request(1, id)
        assertEquals(setOf(id), rig.deleteRoadmap.pending.value)
        rig.deleteRoadmap.undo(id)
        rig.deleteRoadmap.confirm(id) // nothing pending: nothing happens
        assertTrue(rig.roadmaps.observe(id).first() != null)
        rig.deleteRoadmap.request(1, id)
        rig.deleteRoadmap.confirm(id)
        testScheduler.advanceUntilIdle()
        testScheduler.runCurrent()
        assertEquals(null, rig.roadmaps.observe(id).first())
        assertTrue(rig.deleteRoadmap.pending.value.isEmpty())
    }

    @Test
    fun eachStageKeepsWhatPassesForItsLevel_aVideoJudgedUnder40NeverShows_evenLeavingOne() = runTest {
        val rig = rig()
        // Beginner: only the first of its videos is at that level.
        rig.contentScores.verdict = { context, input ->
            val stage = (context as JudgeContext.Stage).stage.name
            val id = input.candidate.video.id
            FakeContentScoreRepository.ok(id, fit = if (stage == StageName.Beginner && !id.endsWith("-0")) 15 else 70)
        }
        val roadmap = rig.roadmaps.observe(rig.build()).first()!!

        assertEquals(listOf(1, 4, 4), roadmap.stages.map { it.videos.size })
        assertEquals(true, roadmap.stages.first().videos.single().contentChecked)
    }

    @Test
    fun aStageWhoseJudgingFails_isFilledTo3_withTitleOrderVideosMarkedRankedByTitle() = runTest {
        val rig = rig()
        rig.contentScores.failWhen =
            { inputs -> inputs.first().candidate.video.id.startsWith("learn-guitar-intermediate") }
        val roadmap = rig.roadmaps.observe(rig.build()).first()!!

        val intermediate = roadmap.stages.single { it.name == StageName.Intermediate }
        assertEquals(3, intermediate.videos.size)
        assertTrue(intermediate.videos.all { it.contentChecked == false })
        assertTrue(
            roadmap.stages.filter { it != intermediate }.all { s ->
                s.videos.size == 4 &&
                    s.videos.all { it.contentChecked == true }
            }
        )
    }

    @Test
    fun captionsGoToTheTop4OfEachStageFirst() = runTest {
        val rig = rig()
        rig.build()
        val (asked, downloads) = rig.captions.reads.single()
        val roadmapIds = rig.contentScores.calls.map { call -> call.second.map { it.candidate.video.id } }
        assertEquals(roadmapIds.flatMap { it.take(4) }, asked.take(downloads))
    }

    @Test
    fun aRoadmapInHindiUrdu_searchesIndiaAndPakistan_keepsItsChoice_andARebuildCanChangeIt() = runTest {
        val rig = rig()
        val hindi = ContentLanguages.of(listOf(LanguageGroup.HI_UR))
        val id = (rig.buildRoadmap(1, "Learn guitar", usGb, null, hindi) as AppResult.Success).value

        // Every stage's search is in Hindi · Urdu, in its home countries in turn; the plan was told so.
        assertEquals(listOf("IN", "PK", "IN"), rig.api.searchedRegions)
        assertEquals(listOf("hi", "hi", "hi"), rig.api.searchedLanguages)
        val plan = rig.openAi.chatRequests.first { FakeOpenAiApi.isPlan(it) }
        assertTrue(plan.messages.last().content.contains("Search languages, in turn: Hindi or Urdu"))
        assertEquals(hindi, rig.roadmaps.observe(id).first()!!.languages)

        // Changing them on the roadmap rebuilds it in place with the new choice.
        val both = ContentLanguages.of(listOf(LanguageGroup.ENGLISH, LanguageGroup.HI_UR))
        assertEquals(AppResult.Success(id), rig.buildRoadmap(1, "Learn guitar", usGb, id, both))
        assertEquals(both, rig.roadmaps.observe(id).first()!!.languages)
        assertEquals(listOf("US", "IN", "GB"), rig.api.searchedRegions.drop(3))
    }
}
