package app.caloriecount.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import app.caloriecount.MainActivity
import app.caloriecount.domain.TrendRange
import app.caloriecount.domain.periodContaining
import app.caloriecount.domain.shift
import app.caloriecount.ui.format.formatDayHeader
import app.caloriecount.ui.trends.periodLabel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Opening a tab from another one shows today; anything else keeps the date. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class TabDateUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val today = LocalDate.now()

    private fun day(back: Long) = today.minusDays(back).let { formatDayHeader(it, today) }
    private fun weightDay(back: Long) = if (back == 0L) "Today, ${day(0)}" else day(back)
    private fun period(range: TrendRange, back: Int) = periodLabel(range, periodContaining(range, today).shift(range, -back))
    private fun week(back: Int) = period(TrendRange.WEEK, back)

    /** Waits for the text, and for the tab change to finish. */
    private fun await(text: String) {
        rule.waitUntilAtLeastOneExists(hasText(text), 10_000)
        rule.waitForIdle()
        rule.onNode(hasText(text)).assertExists()
    }

    private fun openTab(label: String) {
        rule.onNode(hasText(label) and hasClickAction()).performClick()
        rule.waitForIdle()
    }

    private fun tapIcon(description: String) = rule.onNode(hasContentDescription(description)).performClick()

    private fun openDayFromChart() {
        rule.waitUntilAtLeastOneExists(hasText("avg/day"), 10_000)
        rule.waitForIdle()
        fun bounds(text: String) = rule.onNode(hasText(text) and !hasClickAction()).fetchSemanticsNode().boundsInRoot
        val y = (bounds("Calories").bottom + bounds("avg/day").top) / 2
        rule.onRoot().performTouchInput { click(Offset(centerX, y)) }
        rule.waitUntilAtLeastOneExists(hasContentDescription("Previous day"), 10_000)
        rule.waitForIdle()
    }

    /** Leaves Today on yesterday. */
    private fun goBackADayOnToday() {
        await(day(0))
        tapIcon("Previous day")
        await(day(1))
    }

    private fun goBackAWeekOnTrends() {
        openTab("Trends")
        await(week(0))
        tapIcon("Previous period")
        await(week(1))
    }

    private fun goBackADayOnWeight() {
        openTab("Weight")
        await(weightDay(0))
        tapIcon("Previous day")
        await(weightDay(1))
    }

    @Test fun todayReturnsToToday() {
        goBackADayOnToday()
        tapIcon("Previous day")
        await(day(2))
        openTab("Weight")
        await(weightDay(0))
        openTab("Today")
        await(day(0))
    }

    @Test fun weightReturnsToToday() {
        goBackADayOnWeight()
        tapIcon("Previous day")
        await(weightDay(2))
        openTab("Trends")
        openTab("Weight")
        await(weightDay(0))
    }

    @Test fun trendsReturnsToTheCurrentPeriod() {
        openTab("Trends")
        openTab("Month")
        await(period(TrendRange.MONTH, 0))
        repeat(2) { tapIcon("Previous period") }
        await(period(TrendRange.MONTH, 2))
        openTab("Today")
        openTab("Trends")
        await(period(TrendRange.MONTH, 0))
        rule.onNode(hasText("Month") and hasClickAction()).assertIsSelected()
    }

    @Test fun settingsCountsAsLeaving() {
        goBackADayOnToday()
        openTab("Settings")
        openTab("Today")
        await(day(0))
    }

    @Test fun systemBackReturnsToToday() {
        goBackADayOnToday()
        openTab("Weight")
        await(weightDay(0))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        await(day(0))
        rule.onNode(hasText("Today") and hasClickAction()).assertIsSelected()
    }

    @Test fun quickSwitchStillShowsToday() {
        goBackADayOnToday()
        rule.mainClock.autoAdvance = false
        rule.onNode(hasText("Weight") and hasClickAction()).performClick()
        rule.mainClock.advanceTimeByFrame()
        rule.onNode(hasText("Today") and hasClickAction()).performClick()
        rule.mainClock.autoAdvance = true
        await(day(0))
    }

    private fun leaveAndReturn() {
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
    }

    private fun rotate() {
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
    }

    private fun datesSurvive(interrupt: () -> Unit) {
        goBackADayOnToday()
        interrupt()
        await(day(1))
        goBackAWeekOnTrends()
        interrupt()
        await(week(1))
        goBackADayOnWeight()
        interrupt()
        await(weightDay(1))
        // Once more on Today, now that it has been left and opened again.
        openTab("Today")
        goBackADayOnToday()
        interrupt()
        await(day(1))
    }

    @Test fun leavingTheAppKeepsTheDate() = datesSurvive(::leaveAndReturn)

    @Test fun rotationKeepsTheDate() = datesSurvive(::rotate)

    @Test fun backFromAnOpenedDayKeepsThePeriod() {
        goBackAWeekOnTrends()
        openDayFromChart()
        tapIcon("Back")
        await(week(1))
    }

    @Test fun openedDayIsNotReset() {
        goBackAWeekOnTrends()
        openDayFromChart()
        val monday = periodContaining(TrendRange.WEEK, today).start.minusWeeks(1)
        val shown = (0L..6L).count { d ->
            rule.onAllNodes(hasText(formatDayHeader(monday.plusDays(d), today))).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("days of the past week shown", 1, shown)
    }

    @Test fun leavingFromAnOpenedDayResetsTrends() {
        goBackAWeekOnTrends()
        openDayFromChart()
        openTab("Weight")
        openTab("Trends")
        await(week(0))
    }
}
