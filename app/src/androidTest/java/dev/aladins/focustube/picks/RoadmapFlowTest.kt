package dev.aladins.focustube.picks

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.debug.HiltTestActivity
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.RoadmapRepository
import dev.aladins.focustube.navigation.AppScaffold
import dev.aladins.focustube.navigation.AppUiState
import dev.aladins.focustube.testing.FakeOpenAiApi
import dev.aladins.focustube.testing.FakeSettingsStore
import dev.aladins.focustube.testing.FakeYouTubeApi
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Roadmap end to end on the phone (fake YouTube and OpenAI APIs: 0 real units, 0 real calls). */
@HiltAndroidTest
class RoadmapFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var personas: PersonaRepository

    @Inject lateinit var roadmaps: RoadmapRepository

    @Inject lateinit var openAi: FakeOpenAiApi

    @Inject lateinit var youTube: FakeYouTubeApi

    @Inject lateinit var store: FakeSettingsStore

    private var guitar = 0L

    private fun text(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        val persona =
            runBlocking {
                store.setKey(ApiKey.OpenAi, "test-openai-key")
                guitar = personas.create("Guitar", "Learn fingerstyle guitar", listOf(Region("US")))
                personas.setCurrent(guitar)
                personas.observe(guitar).first()!!
            }
        composeRule.setContent { FocusTubeTheme { AppScaffold(appState = AppUiState.Ready(persona)) } }
    }

    @Test
    fun buildOpensTheRoadmap_doneCollapsesAndCounts_deleteHasUndo() {
        waitFor(hasText(text(R.string.picks_tab_roadmap)))
        composeRule.onNodeWithText(text(R.string.picks_tab_roadmap)).performClick()
        waitFor(hasText(text(R.string.action_build_roadmap)))
        composeRule.onNodeWithText(text(R.string.action_build_roadmap)).performClick()

        // The new roadmap opens by itself: three stages, the first with its videos.
        val beginner = text(R.string.stage_beginner)
        waitFor(hasContentDescription(text(R.string.action_mark_stage_done, beginner)))
        assertEquals(3, youTube.searchCalls)
        // One plan call and one assign call; every other call is the content judge.
        assertEquals(1, openAi.chatRequests.count { FakeOpenAiApi.isPlan(it) })
        assertEquals(1, openAi.chatRequests.count { FakeOpenAiApi.isAssign(it) })
        val judgeCalls = openAi.chatRequests.count { FakeOpenAiApi.isJudge(it) }
        assertTrue(judgeCalls > 0)
        assertEquals(2 + judgeCalls, openAi.chatRequests.size)
        composeRule.onNodeWithText("Learn the Beginner part").assertExists()

        composeRule.onNodeWithContentDescription(text(R.string.action_mark_stage_done, beginner)).performClick()
        waitFor(hasContentDescription(text(R.string.action_mark_stage_not_done, beginner)))

        composeRule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        waitFor(hasText(text(R.string.roadmap_list_title).uppercase()))
        waitFor(hasText("1 OF 3 STAGES DONE", substring = true))

        // The list row, not the topic field (which is prefilled with the same goal).
        composeRule.onNode(hasText("Learn fingerstyle guitar", substring = true) and !hasSetTextAction()).performClick()
        waitFor(hasContentDescription(text(R.string.action_more_options)))
        // The top bar's ⋯ comes first; rows have their own.
        composeRule.onAllNodesWithContentDescription(text(R.string.action_more_options))[0].performClick()
        waitFor(hasText(text(R.string.action_delete_roadmap)))
        composeRule.onNodeWithText(text(R.string.action_delete_roadmap)).performClick()
        waitFor(hasText(text(R.string.roadmap_deleted)))
        composeRule.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(hasText("1 OF 3 STAGES DONE", substring = true))
        runBlocking { assertEquals(1, roadmaps.observeSummaries(guitar).first().size) }
        assertEquals(3, youTube.searchCalls) // opening and deleting cost nothing
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
