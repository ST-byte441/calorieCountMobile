package app.caloriecount.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.Serving
import app.caloriecount.settings.ThemeChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Themes change rows, buttons and menus, so everything you do with a food is checked in each one. */
@OptIn(ExperimentalTestApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class EveryThemeTest(private val choice: ThemeChoice) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as CalorieApp).container
    private val style = choice.theme(phoneIsDark = false).style

    @Before fun useTheme() = theme(choice)

    /** The settings file outlives each test. */
    @After fun backToLight() = theme(ThemeChoice.LIGHT)

    private fun theme(choice: ThemeChoice) {
        val c = container
        runBlocking(Dispatchers.IO) { c.settings.setTheme(choice) }
        rule.waitUntil(10_000) { c.theme.value == choice }
        rule.waitForIdle()
    }

    private fun stored(): List<FoodEntry> {
        val days = container.days
        return runBlocking(Dispatchers.IO) { days.observeDay(LocalDate.now()).first().entries }
    }

    private fun waitForStored(what: String, check: (List<FoodEntry>) -> Boolean) =
        rule.waitUntil(what, 10_000) { check(stored()) }

    private fun await(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
    private fun button(description: String) = rule.onNodeWithContentDescription(description)
    private fun field(label: String) = rule.onNode(hasText(label) and hasSetTextAction())

    /** Near the top, above the amount buttons. */
    private fun openEdit(food: String) {
        rule.onNode(hasText(food) and hasClickAction()).performTouchInput { click(Offset(centerX, 24f)) }
        await("Edit entry")
    }

    private fun delete(food: String) {
        when (style.rowAction) {
            RowAction.TRASH -> button("Delete $food").performClick()
            RowAction.MENU -> { button("Options for $food").performClick(); tap("Delete") }
        }
    }

    @Test fun everythingYouDoWithAFood() {
        // Add
        tap("+ Add food")
        tap("Enter calories")
        field("What did you eat?").performTextInput("Coffee")
        field("Calories").performTextInput("5")
        rule.onNode(hasText("Save") and hasClickAction()).performScrollTo().performClick()
        waitForStored("added") { it.map { e -> e.name } == listOf("Coffee") }
        val id = stored().single().id
        rule.waitUntilExactlyOneExists(hasContentDescription("One more Coffee"), 10_000)

        // Amount
        button("One more Coffee").performClick()
        waitForStored("one more") { it.single().calories == 10 }

        // Edit
        openEdit("Coffee")
        field("Name").performTextReplacement("Latte")
        tap("Save")
        waitForStored("renamed") { it.single().name == "Latte" }
        await("Latte")

        // Delete and Undo
        delete("Latte")
        waitForStored("deleted") { it.isEmpty() }
        await("Undo")
        tap("Undo")
        waitForStored("back again") { it.size == 1 }
        assertEquals(listOf(id to "Latte"), stored().map { it.id to it.name })
        await("Latte")

        // Into a new folder
        when (style.rowAction) {
            RowAction.TRASH -> openEdit("Latte")
            RowAction.MENU -> button("Options for Latte").performClick()
        }
        tap("Move to folder")
        await("New folder")
        tap("New folder")
        field("Name").performTextInput("Breakfast")
        tap("Create")
        waitForStored("in a folder") { it.single().folderId != null }
        await("Breakfast")
    }

    @Test fun dragIntoAFolder() {
        val c = container
        runBlocking(Dispatchers.IO) {
            val rows = c.days.addEntries(LocalDate.now(), listOf(NewEntry("Salad", 150), NewEntry("Ribeye", 100)), EntrySource.MANUAL)
            c.folders.create("Dinner", rows.filter { it.name == "Ribeye" }.map { it.id })
        }
        rule.waitUntilExactlyOneExists(hasText("Dinner") and hasClickAction(), 10_000)
        rule.waitUntilExactlyOneExists(hasText("Salad") and hasClickAction(), 10_000)
        rule.waitForIdle()
        val from = button("Reorder or group Salad").fetchSemanticsNode().boundsInRoot.center
        val to = rule.onNode(hasText("Dinner") and hasClickAction()).fetchSemanticsNode().boundsInRoot.let { Offset(it.left + 200f, it.center.y) }
        rule.onRoot().performTouchInput {
            down(from)
            repeat(5) { moveBy((to - currentPosition()!!) / (5f - it)) }
            up()
        }
        await("Moved to Dinner")
        val after = stored()
        assertEquals(listOf("Ribeye", "Salad"), after.map { it.name }.sorted())
        assertNotNull(after.first().folderId)
        assertEquals(after[0].folderId, after[1].folderId)
    }

    @Test fun overGoalTurnsTheBar() {
        val days = container.days
        runBlocking(Dispatchers.IO) { days.addEntries(LocalDate.now(), listOf(NewEntry("Feast", 5000)), EntrySource.MANUAL) }
        await("+3,000 over")
        rule.waitForIdle()
        val bar = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNode().boundsInRoot
        val over = (style.totals as? TotalsStyle.Card)?.over ?: choice.theme(phoneIsDark = false).colors.error
        assertEquals(over, rule.onRoot().captureToImage().toPixelMap()[bar.center.x.toInt(), bar.center.y.toInt()])
    }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun rowFitsNarrowLargeText() {
        val name = "Chicken burrito bowl with rice, beans, cheese and guacamole"
        val days = container.days
        runBlocking(Dispatchers.IO) { days.addEntries(LocalDate.now(), listOf(NewEntry(name, Serving(1, 1.0, 1234.5))), EntrySource.MANUAL) }
        await(name)
        val action = when (style.rowAction) { RowAction.TRASH -> "Delete $name"; RowAction.MENU -> "Options for $name" }
        for (d in listOf("One less $name", "One more $name", action)) {
            button(d).assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ThemeChoice.entries.filter { it != ThemeChoice.MATCH_PHONE }
    }
}
