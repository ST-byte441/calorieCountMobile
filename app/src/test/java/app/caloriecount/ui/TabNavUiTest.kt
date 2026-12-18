package app.caloriecount.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.caloriecount.MainActivity
import app.caloriecount.ui.theme.CompactModern
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A tab in the bottom bar always opens that tab's own screen, whatever was opened from it before. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class TabNavUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun await(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
    private fun awaitDay() = rule.waitUntilAtLeastOneExists(hasContentDescription("Previous day"), 10_000)
    private fun bounds(text: String) = rule.onNode(hasText(text) and !hasClickAction()).fetchSemanticsNode().boundsInRoot

    /** Taps a bar in the calorie chart, which opens that day. */
    private fun openDayFromChart() {
        await("avg/day")
        rule.waitForIdle()
        val top = bounds("Calories").bottom
        val bottom = bounds("avg/day").top
        rule.onRoot().performTouchInput { click(Offset(centerX, (top + bottom) / 2)) }
        awaitDay()
    }

    @Test fun trendsTabShowsTrendsAfterADayWasOpenedFromIt() {
        tap("Trends")
        openDayFromChart()
        tap("Today")
        awaitDay()
        tap("Trends")
        await("avg/day")
    }

    @Test fun trendsTabShowsTrendsWhenTappedFromTheOpenedDay() {
        tap("Trends")
        openDayFromChart()
        tap("Trends")
        await("avg/day")
    }

    @Test fun openedDayKeepsTrendsSelectedAndGoesBackToTrends() {
        tap("Trends")
        openDayFromChart()
        rule.onNode(hasText("Trends") and hasClickAction()).assertIsSelected()
        rule.onNode(hasContentDescription("Back")).performClick()
        await("avg/day")
    }

    @Test fun trendsKeepsItsRangeAfterADayWasOpenedFromIt() {
        tap("Trends")
        tap("Month")
        await("avg/week")
        openDayFromChart()
        tap("Weight")
        tap("Trends")
        await("avg/week")
    }

    @Test fun todayHasNoBackArrow() {
        awaitDay()
        rule.onNode(hasContentDescription("Back")).assertDoesNotExist()
    }

    @Test fun tabsAreTabsForScreenReaders() {
        awaitDay()
        val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        for (label in listOf("Today", "Trends", "Weight", "Settings")) {
            val tab = rule.onNode(hasText(label) and hasClickAction() and isTab).assertHeightIsAtLeast(48.dp)
            if (label == "Today") tab.assertIsSelected() else tab.assertIsNotSelected()
        }
    }

    /** The highlight covers the icon and the label, not only the icon. */
    @Test fun highlightCoversTheSelectedTabsLabel() {
        awaitDay()
        val label = rule.onNode(hasText("Today") and !hasClickAction(), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        assertEquals(CompactModern.colors.secondaryContainer, pixels[label.left.toInt() - 4, label.center.y.toInt()])
    }
}
