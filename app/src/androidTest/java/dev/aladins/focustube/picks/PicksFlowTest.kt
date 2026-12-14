package dev.aladins.focustube.picks

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.debug.HiltTestActivity
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.HiddenChannelRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** For you end to end on the phone (fake YouTube and OpenAI APIs: 0 real units, 0 real calls). */
@HiltAndroidTest
class PicksFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var personas: PersonaRepository

    @Inject lateinit var hiddenChannels: HiddenChannelRepository

    @Inject lateinit var openAi: FakeOpenAiApi

    @Inject lateinit var youTube: FakeYouTubeApi

    @Inject lateinit var store: FakeSettingsStore

    private var guitar = 0L

    private fun text(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun status(count: Int) = hasText("$count PICKS", substring = true)

    @Before
    fun setUp() {
        hiltRule.inject()
        // Each search video has its own channel, so "Never show" hides one card.
        youTube.videoFor = { id ->
            FakeYouTubeApi.videoDto(id).let {
                it.copy(snippet = it.snippet.copy(channelId = "UC_$id", channelTitle = "Channel $id"))
            }
        }
        val persona =
            runBlocking {
                store.setKey(ApiKey.OpenAi, "test-openai-key")
                guitar = personas.create("Guitar", "Learn fingerstyle guitar.", listOf(Region("US")))
                personas.setCurrent(guitar)
                personas.observe(guitar).first()!!
            }
        composeRule.setContent { FocusTubeTheme { AppScaffold(appState = AppUiState.Ready(persona)) } }
    }

    @Test
    fun findPicks_showMore_thumbsDownUndo_neverShowAndUnhide() {
        waitFor(hasText(text(R.string.action_find_picks)))
        composeRule.onNodeWithText(text(R.string.action_find_picks)).performClick()
        // 4 searches of 6 videos: 24 picks in two pages.
        waitFor(status(12))
        assertEquals(4, youTube.searchCalls)
        // One phrases call and one rank call; every other call is the content judge.
        assertEquals(1, openAi.chatRequests.count { FakeOpenAiApi.isPhrases(it) })
        assertEquals(1, openAi.chatRequests.count { FakeOpenAiApi.isRank(it) })
        val judgeCalls = openAi.chatRequests.count { FakeOpenAiApi.isJudge(it) }
        assertTrue(judgeCalls > 0)
        assertEquals(2 + judgeCalls, openAi.chatRequests.size)
        val callsAfterFind = openAi.chatRequests.size

        val notForMe = text(R.string.pick_not_for_my_goal)
        composeRule.onAllNodesWithContentDescription(notForMe)[0].performClick()
        waitFor(status(11))
        composeRule.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(status(12))

        composeRule.onAllNodesWithContentDescription(text(R.string.action_more_options))[0].performClick()
        val first = "phrase-1-1-US-p1-0"
        waitFor(hasText(text(R.string.pick_never_show_channel, "Channel $first")))
        composeRule.onNodeWithText(text(R.string.pick_never_show_channel, "Channel $first")).performClick()
        waitFor(status(11))
        runBlocking { assertEquals(setOf("UC_$first"), hiddenChannels.observeIds(guitar).first()) }

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(text(R.string.action_show_more)))
        // The "won't be shown again" snackbar may cover the button: use its click action, not a touch.
        composeRule.onNodeWithText(text(R.string.action_show_more)).performSemanticsAction(SemanticsActions.OnClick)
        // Show more judges its page first (OpenAI calls), so the batch end shows once that is done.
        composeRule.waitUntil(TIMEOUT) {
            runCatching {
                composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(text(R.string.picks_batch_end)))
            }.isSuccess
        }
        composeRule.onNode(hasScrollAction()).performScrollToIndex(0)
        waitFor(status(23))
        assertEquals(4, youTube.searchCalls) // Show more is free
        // Show more judges its own page: no phrases or rank call again.
        assertTrue(openAi.chatRequests.drop(callsAfterFind).all { FakeOpenAiApi.isJudge(it) })

        // The hidden channel is listed on Edit persona, and Unhide brings its pick back.
        composeRule.onNodeWithText("Guitar").performClick()
        waitFor(hasContentDescription(text(R.string.personas_edit, "Guitar")))
        composeRule.onNodeWithContentDescription(text(R.string.personas_edit, "Guitar")).performClick()
        waitFor(hasText(text(R.string.hidden_channels_title).uppercase()))
        composeRule.onNodeWithText(text(R.string.action_unhide)).performClick()
        waitFor(hasText(text(R.string.action_undo)))
        runBlocking { assertEquals(emptySet<String>(), hiddenChannels.observeIds(guitar).first()) }
    }

    @Test
    fun withoutAKeyPicksShowsTheKeyScreen() {
        runBlocking { store.clearKey(ApiKey.OpenAi) }
        waitFor(hasText(text(R.string.missing_key_openai_title)))
        composeRule.onNodeWithText(text(R.string.picks_tab_roadmap)).performClick()
        waitFor(hasText(text(R.string.missing_key_openai_title)))
        assertEquals(0, openAi.chatRequests.size)
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
