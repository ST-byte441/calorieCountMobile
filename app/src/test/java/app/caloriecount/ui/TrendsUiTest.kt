package app.caloriecount.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.caloriecount.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The calorie stats sit under the calorie chart, and each tab shows its own. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class TrendsUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun await(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
    /** The text that isn't a button, so the "Weight" title rather than the Weight tab. */
    private fun bounds(text: String) = rule.onNode(hasText(text) and !hasClickAction()).fetchSemanticsNode().boundsInRoot

    @Test fun statsSitUnderCaloriesAndAboveWeight() {
        tap("Trends")
        await("avg/day")
        assertTrue(bounds("avg/day").bottom <= bounds("Weight").top)
        assertTrue(bounds("Calories").bottom <= bounds("avg/day").top)
        rule.onNode(hasText("Total", substring = true)).assertDoesNotExist()
        rule.onNodeWithText("avg/week").assertDoesNotExist()
    }

    @Test fun eachTabShowsItsOwnAverages() {
        tap("Trends")
        await("avg/day")
        tap("Month")
        await("avg/week")
        rule.onNodeWithText("avg/month").assertDoesNotExist()
        tap("3M")
        await("avg/month")
        rule.onNodeWithText("avg/week").assertExists()
    }

    /** The day counts are one line of text between the average tiles and the weight section. */
    @Test fun countsLineSitsUnderAverageTiles() {
        tap("Trends")
        rule.waitUntilAtLeastOneExists(hasText("over goal", substring = true), 10_000)
        val counts = rule.onNode(hasText("over goal", substring = true)).fetchSemanticsNode().boundsInRoot
        assertTrue(counts.top >= bounds("avg/day").bottom)
        assertTrue(counts.bottom <= bounds("Weight").top)
        rule.onNode(hasText("not logged", substring = true) and hasText("fast", substring = true)).assertExists()
    }
}
