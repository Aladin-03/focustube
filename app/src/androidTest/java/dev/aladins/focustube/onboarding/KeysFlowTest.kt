package dev.aladins.focustube.onboarding

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.debug.HiltTestActivity
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.navigation.AppScaffold
import dev.aladins.focustube.navigation.AppUiState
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

/** Keys welcome (22), the missing-key screen (19), the guides (23) and the key sheet, end to end (fake keys). */
@HiltAndroidTest
class KeysFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var personas: PersonaRepository

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var store: FakeSettingsStore

    @Inject lateinit var youTube: FakeYouTubeApi

    private fun text(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(5_000) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForText(@StringRes id: Int) = waitFor(hasText(text(id)))

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking { store.clearKey(ApiKey.YouTube) }
    }

    /** The app shell as MainActivity shows it, following the YouTube key (+ on Channels). */
    private fun showApp(appState: AppUiState) {
        composeRule.setContent {
            val hasYouTubeKey by settings.observeHasKey(ApiKey.YouTube).collectAsStateWithLifecycle(false)
            FocusTubeTheme { AppScaffold(appState = appState, hasYouTubeKey = hasYouTubeKey) }
        }
    }

    @Test
    fun firstOpen_pastingAKeyTestsIt_continueGoesToWelcome_andMarksItSeen() {
        showApp(AppUiState.NeedsKeysIntro)
        waitForText(R.string.keys_welcome_title)
        // The YouTube card comes first: its field and Save and test.
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("test-youtube-key")
        composeRule.onAllNodesWithText(text(R.string.key_save))[0].performClick()
        waitForText(R.string.key_works)
        runBlocking {
            assertEquals("test-youtube-key", store.key(ApiKey.YouTube))
            assertEquals(1L, youTube.unitsSpent) // the test is one 1-unit call
        }

        composeRule.onNodeWithText(text(R.string.keys_welcome_continue)).performScrollTo().performClick()
        waitForText(R.string.welcome_title)
        runBlocking { assertTrue(settings.observeKeysIntroSeen().first()) }
    }

    @Test
    fun firstOpen_closeWithNoKeys_goesToWelcome() {
        showApp(AppUiState.NeedsKeysIntro)
        waitForText(R.string.keys_welcome_title)
        waitFor(hasContentDescription(text(R.string.keys_welcome_close)))
        composeRule.onNode(hasContentDescription(text(R.string.keys_welcome_close))).performClick()
        waitForText(R.string.welcome_title)
        runBlocking {
            assertTrue(settings.observeKeysIntroSeen().first())
            assertEquals(null, store.key(ApiKey.YouTube))
        }
    }

    @Test
    fun missingKey_howToGetItOpensTheGuide_pasteYourKeyOpensTheSheet_andTheTabComesBack() {
        val persona =
            runBlocking {
                val id = personas.create("General", null, listOf(Region("US")))
                personas.setCurrent(id)
                personas.observe(id).first()!!
            }
        // General has no goal: it opens on Channels, which needs the YouTube key.
        showApp(AppUiState.Ready(persona))
        waitForText(R.string.missing_key_youtube_title)
        waitForText(R.string.missing_key_youtube_line)
        assertTrue(
            "+ should be hidden without a YouTube key",
            composeRule.onAllNodes(hasContentDescription(text(R.string.add_channel_title)))
                .fetchSemanticsNodes().isEmpty()
        )

        composeRule.onNodeWithText(text(R.string.key_how_to_get)).performClick()
        waitForText(R.string.guide_youtube_title)
        waitForText(R.string.guide_youtube_open)
        composeRule.onNodeWithText(text(R.string.guide_paste)).performScrollTo().performClick()

        // Settings, with the YouTube key's sheet open.
        waitForText(R.string.key_youtube_explainer)
        composeRule.onNode(hasSetTextAction()).performTextInput("test-youtube-key")
        composeRule.onNodeWithText(text(R.string.key_save)).performClick()
        waitForText(R.string.key_works)
        runBlocking { assertEquals("test-youtube-key", store.key(ApiKey.YouTube)) }

        // Back on Channels: the tab's own content again, and + is back.
        composeRule.onNode(hasContentDescription(text(R.string.action_back))).performClick()
        waitForText(R.string.channels_empty_title)
        waitFor(hasContentDescription(text(R.string.add_channel_title)))
    }

    @Test
    fun missingKey_addKeyOpensSettingsAtThatKey() {
        val persona =
            runBlocking {
                store.setKey(ApiKey.YouTube, "test-youtube-key")
                val id = personas.create("Guitar", "Learn fingerstyle guitar.", listOf(Region("US")))
                personas.setCurrent(id)
                personas.observe(id).first()!!
            }
        // A goal persona opens on Picks, which also needs the OpenAI key.
        showApp(AppUiState.Ready(persona))
        waitForText(R.string.missing_key_openai_title)
        composeRule.onNodeWithText(text(R.string.missing_key_add)).performClick()
        waitForText(R.string.key_openai_explainer)
    }
}
