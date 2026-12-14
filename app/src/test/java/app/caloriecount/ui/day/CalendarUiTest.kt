package app.caloriecount.ui.day

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.ui.format.formatDayHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class CalendarUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val today = LocalDate.now()
    // A whole month in the past, so the test doesn't depend on the day it runs.
    private val month = today.withDayOfMonth(1).minusMonths(1)
    private fun name(d: LocalDate) = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US).format(d)

    @Before fun seed() {
        val days = (rule.activity.application as CalorieApp).container.days
        runBlocking(Dispatchers.IO) {
            days.addEntries(month.withDayOfMonth(10), listOf(NewEntry("Toast", 100)), EntrySource.MANUAL)
            days.markFast(month.withDayOfMonth(11))
        }
    }

    private fun openLastMonth() {
        rule.onNodeWithText(formatDayHeader(today, today)).performClick()
        rule.waitUntilExactlyOneExists(hasContentDescription("Previous month"), 10_000)
        rule.onNodeWithContentDescription("Previous month").performClick()
        rule.waitUntilExactlyOneExists(hasContentDescription("${name(month.withDayOfMonth(10))}, logged"), 10_000)
    }

    @Test fun arrowsAreLargeAndChangeTheDay() {
        rule.onNodeWithContentDescription("Next day").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Previous day").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        rule.waitUntilExactlyOneExists(hasText(formatDayHeader(today.minusDays(1), today)), 10_000)
        rule.onNodeWithContentDescription("Next day").assertIsEnabled()
    }

    @Test fun calendarTellsDaysApartAndOpensOne() {
        openLastMonth()
        rule.onNodeWithContentDescription("${name(month.withDayOfMonth(9))}").assertIsDisplayed()
        rule.onNodeWithContentDescription("${name(month.withDayOfMonth(11))}, fast").assertIsDisplayed()
        rule.onNodeWithContentDescription("${name(month.withDayOfMonth(12))}, not logged").assertIsDisplayed()
        listOf("Logged", "Fast", "Not logged").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.onNodeWithContentDescription("${name(month.withDayOfMonth(12))}, not logged").performClick()
        rule.waitUntilExactlyOneExists(hasText(formatDayHeader(month.withDayOfMonth(12), today)), 10_000)
        rule.onNodeWithContentDescription("Previous month").assertDoesNotExist()
    }

    @Test fun todayIsSelectedAndNextMonthIsBlocked() {
        rule.onNodeWithText(formatDayHeader(today, today)).performClick()
        rule.waitUntilExactlyOneExists(hasContentDescription("${name(today)}, today"), 10_000)
        rule.onNodeWithContentDescription("${name(today)}, today").assertIsSelected()
        rule.onNodeWithContentDescription("Next month").assertIsNotEnabled()
        rule.onNodeWithText("Close").performClick()
        rule.waitUntilDoesNotExist(hasContentDescription("Next month"), 10_000)
    }

    @Test @Config(qualifiers = "w320dp-h480dp-xhdpi", fontScale = 1.3f) fun fitsSmallScreenWithLargeText() = checkReachable()

    @Test @Config(qualifiers = "w640dp-h360dp-xhdpi") fun fitsLandscape() = checkReachable()

    private fun checkReachable() {
        openLastMonth()
        rule.onNodeWithContentDescription("${name(month.plusMonths(1).minusDays(1))}, not logged").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Not logged").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Close").performScrollTo().assertIsDisplayed()
    }
}
