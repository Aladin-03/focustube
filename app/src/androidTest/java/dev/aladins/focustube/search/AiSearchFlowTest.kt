package dev.aladins.focustube.search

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
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.debug.HiltTestActivity
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.navigation.AppScaffold
import dev.aladins.focustube.navigation.AppUiState
import dev.aladins.focustube.testing.FakeOpenAiApi
import dev.aladins.focustube.testing.FakeSettingsStore
import dev.aladins.focustube.testing.FakeYouTubeApi
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** AI search end to end on the phone (fake YouTube and OpenAI APIs: 0 real units, 0 real calls). */
@HiltAndroidTest
class AiSearchFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var personas: PersonaRepository

    @Inject lateinit var openAi: FakeOpenAiApi

    @Inject lateinit var youTube: FakeYouTubeApi

    @Inject lateinit var store: FakeSettingsStore

    private fun text(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private val rankCalls: Int get() = openAi.chatRequests.count { FakeOpenAiApi.isSearchRank(it) }

    private fun open(withKey: Boolean) {
        val persona = runBlocking {
            if (withKey) store.setKey(ApiKey.OpenAi, "test-openai-key")
            val id = personas.create("Guitar", "Learn fingerstyle guitar.", listOf(Region("US"), Region("GB")))
            personas.setCurrent(id)
            personas.observe(id).first()!!
        }
        composeRule.setContent { FocusTubeTheme { AppScaffold(appState = AppUiState.Ready(persona)) } }
        composeRule.onNodeWithText(text(R.string.tab_search)).performClick()
        waitFor(hasSetTextAction())
    }

    private fun search(query: String) {
        composeRule.onNode(hasSetTextAction()).performTextInput(query)
        composeRule.onNode(hasSetTextAction()).performImeAction()
    }

    @Before
    fun setUp() = hiltRule.inject()

    @Test
    fun aiIsFirst_resultsShowReasons_recentReopensForFree() {
        open(withKey = true)
        search("travis picking")
        waitFor(hasText("Matches 1"))
        // 2 regions of 6 videos, ranked once.
        assertEquals(listOf("US", "GB"), youTube.searchedRegions)
        assertEquals(1, rankCalls)
        waitFor(hasText("12 RESULTS", substring = true))
        assertEquals(
            true,
            composeRule.onAllNodes(hasText(text(R.string.tag_new_voice).uppercase()), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        composeRule.onNodeWithContentDescription(text(R.string.action_clear_search)).performClick()
        waitFor(hasText(text(R.string.search_recent_ai).uppercase()))
        composeRule.onNodeWithText("travis picking").performClick()
        waitFor(hasText("Matches 1"))
        assertEquals(2, youTube.searchCalls)
        assertEquals(1, rankCalls)
    }

    @Test
    fun notForMyGoalRemovesTheRow_undoBringsItBack() {
        open(withKey = true)
        search("travis picking")
        waitFor(hasText("Matches 1"))
        composeRule.onAllNodesWithContentDescription(text(R.string.action_more_options))[0].performClick()
        waitFor(hasText(text(R.string.pick_not_for_my_goal)))
        composeRule.onNodeWithText(text(R.string.pick_not_for_my_goal)).performClick()
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodes(hasText("Matches 1")).fetchSemanticsNodes().isEmpty() }
        waitFor(hasText(text(R.string.action_undo)))
        composeRule.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(hasText("Matches 1"))
    }

    @Test
    fun withoutAKeyClassicIsFirst_aiAsksForTheKey_useClassicGoesBack() {
        open(withKey = false)
        composeRule.onNodeWithText(text(R.string.search_mode_ai)).performClick()
        waitFor(hasText(text(R.string.missing_key_openai_title)))
        composeRule.onNodeWithText(text(R.string.missing_key_add)).assertExists()
        composeRule.onNodeWithText(text(R.string.key_how_to_get)).assertExists()
        composeRule.onNodeWithText(text(R.string.action_use_classic_search)).performClick()
        waitFor(hasContentDescription(text(R.string.regions_chip_description, "US, UK")))
        waitFor(hasText(text(R.string.filter_shorts)))
        search("travis picking")
        waitFor(hasText("Video travis-picking-US-p1-1"))
        assertEquals(0, openAi.chatRequests.size)
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
