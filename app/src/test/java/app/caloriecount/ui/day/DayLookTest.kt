package app.caloriecount.ui.day

import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.domain.DayState
import app.caloriecount.domain.Serving
import app.caloriecount.ui.theme.CalorieTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.math.abs

/** How Today looks and behaves in the Compact Modern theme. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class DayLookTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as CalorieApp).container
    private val today = LocalDate.now()

    private fun log(name: String, serving: Serving = Serving(5)) {
        val days = container.days
        runBlocking(Dispatchers.IO) { days.addEntries(today, listOf(NewEntry(name, serving)), EntrySource.MANUAL) }
        rule.waitUntilExactlyOneExists(hasText(name), 10_000)
    }

    private fun markFast() {
        val days = container.days
        runBlocking(Dispatchers.IO) { assertTrue(days.markFast(today)) }
        await("Fast day · 0 Cal")
    }

    private fun await(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
    private fun bounds(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().boundsInRoot

    private fun assertNoFoodLogHeading() {
        rule.onNodeWithText("Food log").assertDoesNotExist()
        rule.onNodeWithText("Sort").assertDoesNotExist()
    }

    @Test fun foodLogHeadingShowsWithFoods() {
        log("Coffee")
        val heading = rule.onNodeWithText("Food log").assertIsDisplayed()
        val sort = rule.onNode(hasText("Sort") and hasClickAction()).assertIsDisplayed()
        val apart = abs(bounds(heading).center.y - bounds(sort).center.y)
        assertTrue("centers are $apart px apart", apart <= with(rule.density) { 8.dp.toPx() })
    }

    @Test fun emptyDaysHaveNoFoodLogHeading() {
        await("Nothing logged yet")
        assertNoFoodLogHeading()
        rule.onNodeWithText("Mark as fast day").assertIsDisplayed()

        rule.onNodeWithContentDescription("Previous day").performClick()
        await("Nothing logged for this day")
        assertNoFoodLogHeading()
        rule.onNodeWithText("Mark as fast day").assertIsDisplayed()

        val tomorrow = today.plusDays(1)
        val state = DayUiState(
            tomorrow, isToday = false, DayState.FUTURE, emptyList(), emptyList(), total = 0, goal = 2000, isOver = false,
            remaining = "2,000 left", confirmAddOnFastDay = false, canGoNext = false, today = today,
        )
        rule.runOnUiThread { rule.activity.setContent { CalorieTheme { DayTotals(state, onMarkFast = {}, onUndoFast = {}) } } }
        await("Nothing logged for this day")
        assertNoFoodLogHeading()
        rule.onNodeWithText("Mark as fast day").assertDoesNotExist()
    }

    @Test fun undoFastClearsTheDay() {
        markFast()
        assertNoFoodLogHeading()
        tap("Undo fast")
        await("Nothing logged yet")
        rule.onNodeWithText("Undo fast").assertDoesNotExist()
    }

    private fun assertNotCutOff(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text).assertIsDisplayed().fetchSemanticsNode()
            .config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        // Not hasVisualOverflow: it compares against the width offered, so it's true for any text that fits with room to spare.
        val l = layouts.single()
        val widest = (0 until l.lineCount).maxOf { l.getLineRight(it) }
        assertTrue("$text is ${widest}px wide in ${l.size}", widest <= l.size.width + 1 && l.multiParagraph.height <= l.size.height + 1)
        assertFalse("$text is shortened", (0 until l.lineCount).any { l.isLineEllipsized(it) })
    }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun bigTotalIsNotCutOff() {
        markFast()
        assertNotCutOff("Fast day · 0 Cal")
        tap("Undo fast")
        await("Nothing logged yet")
        for (name in listOf("Feast", "Feast two", "Feast three")) log(name, Serving(20000))
        await("60,000 Cal")
        assertNotCutOff("60,000 Cal")
    }
}
