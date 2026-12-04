package dev.aladins.focustube.accessibility

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dev.aladins.focustube.core.designsystem.components.MetaText
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.debug.HiltTestActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** A channel name that doesn't fit is cut to one line with "…" instead of breaking mid-word. */
@HiltAndroidTest
class MetaTextTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun setUp() = hiltRule.inject()

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!
            .invoke(results)
        return results.single()
    }

    @Test
    fun aNameThatFitsReadsAsOneLine_asBefore() {
        composeRule.setContent {
            FocusTubeTheme { MetaText("JustinGuitar", "8K views · 2 weeks ago", Modifier.width(400.dp)) }
        }
        composeRule.onNodeWithText("JustinGuitar · 8K views · 2 weeks ago").assertExists()
    }

    @Test
    fun aNameTooWideGetsOneLineWithAnEllipsis_andTheDetailsGoBelow() {
        val name = "ABSOLUTELYUNDERSTANDGUITARLESSONSANDTHEORY"
        composeRule.setContent {
            FocusTubeTheme { MetaText(name, "63K views · 3 years ago", Modifier.width(120.dp)) }
        }
        val channel = layoutOf(name)
        assertEquals(1, channel.lineCount)
        assertTrue("the name is cut with an ellipsis", channel.isLineEllipsized(0))
        composeRule.onNodeWithText("63K views · 3 years ago").assertExists()
    }
}
