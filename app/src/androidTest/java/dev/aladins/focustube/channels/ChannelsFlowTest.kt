package dev.aladins.focustube.channels

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.debug.HiltTestActivity
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.ChannelQuery
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.ChannelRepository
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

/** My channels, Add channel and the channel page end to end (fake YouTube API, 0 real units). */
@HiltAndroidTest
class ChannelsFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var personas: PersonaRepository

    @Inject lateinit var channels: ChannelRepository

    @Inject lateinit var openAi: FakeOpenAiApi

    @Inject lateinit var youTube: FakeYouTubeApi

    @Inject lateinit var store: FakeSettingsStore

    private var general = 0L
    private var guitar = 0L

    private fun text(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(5_000) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        val persona =
            runBlocking {
                guitar = personas.create("Guitar", "Learn fingerstyle guitar.", listOf(Region("US")))
                general = personas.create("General", null, listOf(Region("US")))
                personas.setCurrent(general)
                personas.observe(general).first()!!
            }
        // General has no goal: it opens on My channels.
        composeRule.setContent { FocusTubeTheme { AppScaffold(appState = AppUiState.Ready(persona)) } }
    }

    /** Adds Fred Channel to General (the current persona) through Add channel. */
    private fun addFred() {
        waitFor(hasText(text(R.string.channels_empty_title)))
        composeRule.onNodeWithText(text(R.string.action_add_channel)).performClick()
        waitFor(hasSetTextAction())
        composeRule.onNode(hasSetTextAction()).performTextInput("@fred")
        composeRule.onNode(hasSetTextAction()).performImeAction()
        val add = text(R.string.add_channel_add_named, "Fred Channel", "General")
        waitFor(hasContentDescription(add))
        composeRule.onNodeWithContentDescription(add).performClick()
        waitFor(hasText(text(R.string.add_channel_added).uppercase()))
        composeRule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
    }

    @Test
    fun addingAChannelAddsItToTheCurrentPersonaOnly_andRemovingCanBeUndone() {
        addFred()
        waitFor(hasText("Video fred-u0"))
        runBlocking {
            assertEquals(setOf("UC_fred"), channels.observeFollowedIds(general).first())
            assertEquals(emptySet<String>(), channels.observeFollowedIds(guitar).first())
        }

        composeRule.onNodeWithText(text(R.string.channels_tab_channels, 1)).performClick()
        waitFor(hasText("Fred Channel"))
        composeRule.onNodeWithText("Fred Channel").performTouchInput { swipeLeft() }
        waitFor(hasText(text(R.string.channels_tab_channels, 0)))
        waitFor(hasText(text(R.string.action_undo)))
        composeRule.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(hasText(text(R.string.channels_tab_channels, 1)))
    }

    @Test
    fun channelPageRemovesFromThisPersonaOnly_sortsAndLoadsMore() {
        // A busy channel: the back catalog stops at 300, so More uploads has a 4th page.
        youTube.uploadsPerPage = 100
        youTube.uploadPages = 4
        addFred()
        runBlocking { channels.follow(guitar, "UC_fred") }
        composeRule.onNodeWithText(text(R.string.channels_tab_channels, 1)).performClick()
        waitFor(hasText("Fred Channel"))
        composeRule.onNodeWithText("Fred Channel").performClick()
        waitFor(hasText(text(R.string.channel_remove_from, "General")))
        composeRule.onNodeWithText(text(R.string.channel_remove_from, "General")).performClick()
        waitFor(hasText(text(R.string.channel_add_to, "General")))
        runBlocking { assertEquals(setOf("UC_fred"), channels.observeFollowedIds(guitar).first()) }
        composeRule.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(hasText(text(R.string.channel_remove_from, "General")))
        composeRule.onNodeWithText(text(R.string.sort_popular)).performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(text(R.string.action_more_uploads)))
        composeRule.onNodeWithText(text(R.string.action_more_uploads)).performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Video fred-u399"))
        composeRule.onNodeWithText("Video fred-u399").assertIsDisplayed()
    }

    @Test
    fun feedSectionsCollapse_andMarkCompleteHidesAVideoWithUndo() {
        addFred()
        waitFor(hasText("Video fred-u0"))
        val week = text(R.string.feed_section_week)
        composeRule.onNodeWithText(week).performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("Video fred-u0").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithText(week).performClick()
        waitFor(hasText("Video fred-u0"))

        composeRule.onAllNodesWithContentDescription(text(R.string.action_mark_complete))[0].performClick()
        waitFor(hasText(text(R.string.marked_complete)))
        composeRule.onNodeWithText("Video fred-u0").assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(hasText("Video fred-u0"))
    }

    @Test
    fun goalPersonaWithoutKeySeesTheNote_withKeyNewWithLevels_andReopeningCallsNothing() {
        runBlocking {
            // The current persona gets a goal; the fake scores Fred's videos 90 for it.
            personas.update(general, "General", "Learn with Fred")
            channels.find(ChannelQuery.Handle("fred"))
            channels.follow(general, "UC_fred")
        }
        composeRule.onNodeWithText(text(R.string.tab_library)).performClick()
        composeRule.onNodeWithText(text(R.string.tab_channels)).performClick()
        waitFor(hasText(text(R.string.feed_no_key_note)))
        composeRule.onNodeWithText(text(R.string.action_open_settings)).assertIsDisplayed()
        assertEquals(0, openAi.scoringCalls)

        // The key is saved (in Settings), then the feed opens again: it sorts once.
        runBlocking { store.setKey(ApiKey.OpenAi, "test-openai-key") }
        composeRule.onNodeWithText(text(R.string.tab_library)).performClick()
        composeRule.onNodeWithText(text(R.string.tab_channels)).performClick()
        waitFor(hasText(text(R.string.feed_section_new)))
        waitFor(hasContentDescription(text(R.string.level_beginner)))
        assertEquals(1, openAi.scoringCalls) // 12 uploads: one batch
        val calls = openAi.scoringCalls
        val units = youTube.unitsSpent
        composeRule.onNodeWithText(text(R.string.tab_library)).performClick()
        composeRule.onNodeWithText(text(R.string.tab_channels)).performClick()
        waitFor(hasText(text(R.string.feed_section_new)))
        assertEquals(calls, openAi.scoringCalls)
        assertEquals(units, youTube.unitsSpent)
    }

    @Test
    fun playerChannelButtonOpensTheChannelPage() {
        addFred()
        waitFor(hasText("Video fred-u0"))
        composeRule.onNodeWithText("Video fred-u0").performClick()
        waitFor(hasText(text(R.string.action_channel)))
        composeRule.onNodeWithText(text(R.string.action_channel)).performClick()
        // The fake's videos all name channel "channel-1": its page opens (fetched for 3 units).
        waitFor(hasText("Channel-1 Channel"))
    }
}
