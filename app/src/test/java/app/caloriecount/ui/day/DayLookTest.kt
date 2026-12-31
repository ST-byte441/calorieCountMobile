package app.caloriecount.ui.day

import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.DayItem
import app.caloriecount.domain.DayState
import app.caloriecount.domain.Serving
import app.caloriecount.settings.Handedness
import app.caloriecount.ui.theme.CalorieTheme
import app.caloriecount.ui.theme.LightTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    /** The settings file outlives each test, so the next one would start left-handed. */
    @After fun backToRightHanded() {
        val settings = container.settings
        runBlocking(Dispatchers.IO) { settings.setHandedness(Handedness.RIGHT) }
    }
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
        val getLayout = rule.onNode(hasText(text), useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!
        assertTrue(getLayout(layouts))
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

    private fun stored(): List<FoodEntry> {
        val days = container.days
        return runBlocking(Dispatchers.IO) { days.observeDay(today).first().entries }
    }

    @Test fun trashDeletesWithUndo() {
        log("Coffee")
        val id = stored().single().id
        rule.onNodeWithContentDescription("Delete Coffee").performClick()
        await("Deleted")
        rule.waitUntil(10_000) { stored().isEmpty() }
        tap("Undo")
        rule.waitUntil(10_000) { stored().isNotEmpty() }
        assertEquals(listOf(id to "Coffee"), stored().map { it.id to it.name })
    }

    @Test fun undoRestoresTheOnlyFoodInAFolder() {
        log("Ribeye")
        val folders = container.folders
        val id = stored().single().id
        runBlocking(Dispatchers.IO) { folders.create("Dinner", listOf(id)) }
        await("Dinner")
        tap("Dinner")
        await("Ribeye")
        rule.onNodeWithContentDescription("Delete Ribeye").performClick()
        rule.waitUntil(10_000) { stored().isEmpty() }
        rule.waitUntilDoesNotExist(hasText("Dinner"), 10_000)
        tap("Undo")
        rule.waitUntil(10_000) { stored().isNotEmpty() }
        await("Dinner")
        val days = container.days
        val folder = runBlocking(Dispatchers.IO) { days.observeDay(today).first().items }.filterIsInstance<DayItem.Folder>().single()
        assertEquals("Dinner", folder.folder.name)
        assertEquals(listOf("Ribeye"), folder.entries.map { it.name })
    }

    /** Real touches, because a disabled button lets them through to the row behind it. */
    @Test fun tapsOnThePillNeverOpenEdit() {
        log("Coffee")
        rule.onNodeWithContentDescription("One less Coffee").performTouchInput { click() }
        rule.waitForIdle()
        rule.onNodeWithText("Edit entry").assertDoesNotExist()
        rule.onNode(hasText("1") and !hasClickAction(), useUnmergedTree = true).performTouchInput { click() }
        rule.waitForIdle()
        rule.onNodeWithText("Edit entry").assertDoesNotExist()
        assertEquals(1.0, stored().single().amount, 0.0)
    }

    @Test fun emojiAndNameAreSeparate() {
        val c = container
        runBlocking(Dispatchers.IO) {
            val tag = c.tags.observeAll().first().first { it.emoji == "☕" }
            c.days.addEntries(today, listOf(NewEntry("Latte", 190, tag.id), NewEntry("Toast", 90)), EntrySource.MANUAL)
        }
        await("Toast")
        fun text(t: String) = bounds(rule.onNode(hasText(t) and !hasClickAction(), useUnmergedTree = true))
        assertTrue("the name is right of the emoji", text("Latte").left >= text("☕").right)
        assertEquals("no gap without an emoji", text("☕").left, text("Toast").left, 1f)
    }

    /** Ribeye and Egg in the open folder Dinner, and Salad outside it. */
    private fun openDinner() {
        val c = container
        runBlocking(Dispatchers.IO) {
            val rows = c.days.addEntries(today, listOf("Ribeye", "Egg", "Salad").map { NewEntry(it, 100) }, EntrySource.MANUAL)
            c.folders.create("Dinner", rows.filter { it.name != "Salad" }.map { it.id })
        }
        await("Dinner")
        tap("Dinner")
        await("Ribeye")
        rule.waitForIdle()
    }

    private fun row(text: String) = bounds(rule.onNode(hasText(text) and hasClickAction()))
    private fun label(text: String) = bounds(rule.onNode(hasText(text) and !hasClickAction(), useUnmergedTree = true))

    /** The color where the folder line is drawn, at the height of [rowBounds]. */
    private fun lineColorAt(rowBounds: Rect): Color {
        val x = with(rule.density) { (20 + 12).dp.toPx() }
        return rule.onRoot().captureToImage().toPixelMap()[x.toInt(), rowBounds.center.y.toInt()]
    }

    @Test fun openFolderDrawsALineBesideItsFoods() {
        openDinner()
        val line = LightTheme.style.folderLine
        assertEquals(line, lineColorAt(row("Ribeye")))
        assertEquals(line, lineColorAt(row("Egg")))
        assertEquals(line, lineColorAt(bounds(rule.onNodeWithContentDescription("Add food to Dinner"))))
        assertNotEquals(line, lineColorAt(row("Salad")))
    }

    /** Touching the folder, the food would look like part of it. */
    @Test fun foodBelowAFolderIsApartFromIt() {
        openDinner()
        val gap = with(rule.density) { 8.dp.toPx() }
        val add = bounds(rule.onNodeWithContentDescription("Add food to Dinner"))
        assertTrue("open", row("Salad").top - add.bottom >= gap - 1)
        tap("Dinner")
        rule.waitUntilDoesNotExist(hasText("Ribeye"), 10_000)
        rule.waitForIdle()
        assertEquals("closed", gap, row("Salad").top - row("Dinner").bottom, 1f)
    }

    @Test fun foodsInAFolderAreIndented() {
        openDinner()
        assertTrue(label("Ribeye").left >= label("Salad").left + with(rule.density) { 16.dp.toPx() })
    }

    @Test fun leftHandedOpenFolder() {
        val settings = container.settings
        runBlocking(Dispatchers.IO) { settings.setHandedness(Handedness.LEFT) }
        openDinner()
        assertEquals(LightTheme.style.folderLine, lineColorAt(row("Ribeye")))
        val handle = bounds(rule.onNodeWithContentDescription("Reorder or group Ribeye"))
        val ribeye = row("Ribeye")
        val calories = rule.onAllNodes(hasText("100 Cal"), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
            .single { it.center.y in ribeye.top..ribeye.bottom }
        assertTrue("the handle is right of the calories", handle.left >= calories.right)
        assertTrue("the handle is on the screen", handle.right <= bounds(rule.onRoot()).right)
    }

    @Test @Config(qualifiers = "w320dp-h1200dp-xhdpi", fontScale = 1.3f)
    fun buttonsKeepTheirSizeWithLongAmounts() {
        val c = container
        val amounts = mapOf("Rice" to 250.0, "Soup" to 1000.0, "Milk" to 1234.5, "Pie" to 12 + 131.0 / 132)
        runBlocking(Dispatchers.IO) {
            val tag = c.tags.observeAll().first().first()
            val rows = c.days.addEntries(today, amounts.map { (name, n) -> NewEntry(name, Serving(1, 1.0, n), tag.id) }, EntrySource.MANUAL)
            c.folders.create("Dinner", rows.map { it.id })
        }
        await("Dinner")
        tap("Dinner")
        await("Rice")
        for (name in amounts.keys) for (d in listOf("One less $name", "One more $name", "Delete $name")) {
            rule.onNodeWithContentDescription(d).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        assertNotCutOff("1234 1/2")
        assertNotCutOff("12 131/132")
    }

    /** Inside the row, the outline would cover the calories. */
    @Test fun dropOutlineIsOutsideTheRow() {
        log("Salad")
        log("Egg")
        val from = bounds(rule.onNodeWithContentDescription("Reorder or group Egg")).center
        val target = row("Salad")
        rule.onRoot().performTouchInput {
            down(from)
            repeat(5) { moveBy((Offset(from.x, target.center.y) - currentPosition()!!) / (5f - it)) }
        }
        rule.waitForIdle()
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        // Below the shadow of the card that follows the finger, above the rounded corner.
        val y = (target.bottom - with(rule.density) { 20.dp.toPx() }).toInt()
        val accent = LightTheme.colors.primary
        val right = target.right.toInt()
        assertTrue("outline right of the row", (right until right + 20).any { pixels[it, y] == accent })
        assertFalse("outline inside the row", (right - 6 until right).any { pixels[it, y] == accent })
        rule.onRoot().performTouchInput { cancel() }
    }

    /** A disabled arrow that is darker than an enabled one looks like the one to tap. */
    @Test fun disabledArrowIsFainterThanAnEnabledOne() {
        await("Nothing logged yet")
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        fun fill(description: String) = bounds(rule.onNodeWithContentDescription(description))
            .let { pixels[it.center.x.toInt(), it.top.toInt() + 8] }.luminance()
        assertTrue(fill("Next day") > fill("Previous day"))
    }

    @Test fun outlinedButtonsDontLookDisabled() {
        tap("Settings")
        val button = bounds(rule.onNode(hasText("Add API key") and hasClickAction()))
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        val outline = LightTheme.colors.outline
        assertTrue((0..12).any { pixels[button.center.x.toInt(), button.top.toInt() + it] == outline })
    }
}
