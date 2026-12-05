package dev.aladins.focustube.accessibility

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.debug.HiltTestActivity
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.ChannelQuery
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.HistoryRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.WatchLaterRepository
import dev.aladins.focustube.navigation.AppScaffold
import dev.aladins.focustube.navigation.AppUiState
import dev.aladins.focustube.testing.FakeSettingsStore
import javax.inject.Inject
import kotlin.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Milestone 9 accessibility check over the main screens: every control (anything that can be
 * clicked) is at least 48 x 48 dp to touch and has something TalkBack can read (text or a
 * content description). Controls partly scrolled off screen are skipped.
 */
@HiltAndroidTest
class TouchTargetsAndLabelsTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var personas: PersonaRepository

    @Inject lateinit var channels: ChannelRepository

    @Inject lateinit var watchLater: WatchLaterRepository

    @Inject lateinit var history: HistoryRepository

    @Inject lateinit var store: FakeSettingsStore

    private var personaId = 0L
    private val problems = mutableListOf<String>()

    private fun text(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(10_000) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun showGuitar() {
        val persona =
            runBlocking {
                store.setKey(ApiKey.OpenAi, "test-openai-key")
                personaId = personas.create("Guitar", "Learn fingerstyle guitar.", listOf(Region("US")))
                personas.setCurrent(personaId)
                channels.find(ChannelQuery.Handle("fred"))
                channels.follow(personaId, "UC_fred")
                personas.observe(personaId).first()!!
            }
        composeRule.setContent { FocusTubeTheme { AppScaffold(appState = AppUiState.Ready(persona)) } }
    }

    private fun label(node: SemanticsNode): String? {
        val c = node.config
        return c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()?.takeIf { it.isNotBlank() }
            ?: c.getOrNull(SemanticsProperties.Text)?.joinToString()?.takeIf { it.isNotBlank() }
            ?: c.getOrNull(SemanticsProperties.EditableText)?.text?.takeIf { it.isNotBlank() }
            ?: c.getOrNull(SemanticsProperties.StateDescription)?.takeIf { it.isNotBlank() }
    }

    /** Checks every control on the screen now showing; [screen] names it in the problem list. */
    private fun check(screen: String) {
        composeRule.waitForIdle()
        val min = with(composeRule.density) { 48.dp.toPx() } - 1f
        composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { node ->
            val shown = node.boundsInRoot
            // Partly scrolled away: its visible part says nothing about its size.
            if (shown.width < node.size.width - 1 || shown.height < node.size.height - 1) return@forEach
            val touch = node.touchBoundsInRoot
            val name = label(node)
            val dp = { px: Float -> (px / composeRule.density.density).toInt() }
            if (touch.width < min || touch.height < min) {
                problems += "$screen: \"${name ?: "?"}\" is ${dp(touch.width)}x${dp(touch.height)} dp"
            }
            if (name == null) problems += "$screen: a control with no label at ${shown.topLeft}"
        }
    }

    private fun tab(@StringRes id: Int) = composeRule.onNodeWithText(text(id)).performClick()

    @Test
    fun everyControlOnTheMainScreensIsBigEnoughAndLabelled() {
        showGuitar()
        // Picks: For you before the first batch, then with picks.
        waitFor(hasText(text(R.string.action_find_picks)))
        check("For you, no batch")
        composeRule.onNodeWithText(text(R.string.action_find_picks)).performClick()
        waitFor(hasText("12 PICKS", substring = true))
        check("For you with picks")

        // Roadmap: the list, then a built roadmap.
        composeRule.onNodeWithText(text(R.string.picks_tab_roadmap)).performClick()
        waitFor(hasText(text(R.string.action_build_roadmap)))
        check("Roadmap list")
        composeRule.onNodeWithText(text(R.string.action_build_roadmap)).performClick()
        waitFor(hasContentDescription(text(R.string.action_mark_stage_done, text(R.string.stage_beginner))))
        check("Roadmap detail")
        composeRule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        waitFor(hasText(text(R.string.action_build_roadmap)))

        // Search with results.
        tab(R.string.tab_search)
        waitFor(hasSetTextAction())
        check("Search, before a search")
        composeRule.onNode(hasSetTextAction()).performTextInput("fingerstyle basics")
        composeRule.onNode(hasSetTextAction()).performImeAction()
        waitFor(hasText("Video fingerstyle-basics-US-p1-0"))
        check("Search results")

        // The player (from a search result that isn't a Short), then back.
        composeRule.onNodeWithText("Video fingerstyle-basics-US-p1-1").performClick()
        waitFor(hasContentDescription(text(R.string.action_fullscreen)))
        check("Player")
        composeRule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        waitFor(hasText("Video fingerstyle-basics-US-p1-0"))

        // Channels: feed and list.
        tab(R.string.tab_channels)
        waitFor(hasText(text(R.string.channels_tab_feed)))
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasContentDescription(text(R.string.action_check_now)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        check("Channels feed")
        composeRule.onNodeWithText(text(R.string.channels_tab_channels, 1)).performClick()
        composeRule.waitForIdle()
        check("Channels list")

        // Library: Watch later and History.
        runBlocking {
            watchLater.add(personaId, "fingerstyle-basics-US-p1-0")
            history.save(personaId, "fingerstyle-basics-US-p1-1", WatchProgress(400, 664, true), Clock.System.now())
        }
        tab(R.string.tab_library)
        waitFor(hasText(text(R.string.library_tab_watch_later, 1)))
        check("Watch later")
        composeRule.onNodeWithText(text(R.string.library_tab_history)).performClick()
        waitFor(hasText(text(R.string.day_today)))
        check("History")

        // Settings and Personas.
        composeRule.onNodeWithContentDescription(text(R.string.action_settings)).performClick()
        waitFor(hasText(text(R.string.settings_title)))
        check("Settings")

        // A key sheet and its guide.
        composeRule.onNodeWithText(text(R.string.key_youtube)).performClick()
        waitFor(hasText(text(R.string.key_youtube_explainer)))
        check("YouTube key sheet")
        composeRule.onNodeWithText(text(R.string.key_how_to_get)).performClick()
        waitFor(hasText(text(R.string.guide_youtube_title)))
        check("YouTube guide")
        composeRule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        waitFor(hasText(text(R.string.settings_title)))
        composeRule.onNodeWithContentDescription(text(R.string.action_back)).performClick()

        // The missing-key screen (19): Picks without the OpenAI key.
        runBlocking { store.clearKey(ApiKey.OpenAi) }
        tab(R.string.tab_picks)
        waitFor(hasText(text(R.string.missing_key_openai_title)))
        check("Missing key")

        assertTrue("Touch target or label problems:\n" + problems.distinct().joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun everyControlOnTheKeysWelcomeAndTheOpenAiGuideIsBigEnoughAndLabelled() {
        composeRule.setContent { FocusTubeTheme { AppScaffold(appState = AppUiState.NeedsKeysIntro) } }
        waitFor(hasText(text(R.string.keys_welcome_title)))
        check("Keys welcome")
        composeRule.onAllNodes(hasText(text(R.string.key_how_to_get)))[1].performScrollTo().performClick()
        waitFor(hasText(text(R.string.guide_openai_title)))
        check("OpenAI guide")
        assertTrue("Touch target or label problems:\n" + problems.distinct().joinToString("\n"), problems.isEmpty())
    }
}
