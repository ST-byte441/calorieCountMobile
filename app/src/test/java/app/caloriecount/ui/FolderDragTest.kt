package app.caloriecount.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class FolderDragTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun seed(foods: List<String>, folder: String? = null, inside: List<String> = emptyList()) {
        val container = (rule.activity.application as CalorieApp).container
        runBlocking(Dispatchers.IO) {
            val rows = container.days.addEntries(LocalDate.now(), foods.map { NewEntry(it, 100) }, EntrySource.MANUAL)
            if (folder != null) container.folders.create(folder, rows.filter { it.name in inside }.map { it.id })
        }
        await(folder ?: foods.first())
    }

    private fun stored(): List<FoodEntry> {
        val container = (rule.activity.application as CalorieApp).container
        return runBlocking(Dispatchers.IO) { container.days.observeDay(LocalDate.now()).first().entries }
    }

    private fun await(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
    private fun bounds(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInRoot

    /** The name line of a food or the middle of a folder, away from the buttons. */
    private fun spot(text: String): Offset = bounds(rule.onNodeWithText(text)).let { Offset(it.left + 80f, it.top + 40f) }
    private fun touch(block: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) = rule.onRoot().performTouchInput(block)

    private fun pickUp(at: Offset) {
        touch { down(at); advanceEventTime(700); move() }
        rule.mainClock.advanceTimeBy(700)
    }

    private fun dragTo(to: Offset) = touch { repeat(5) { moveBy((to - currentPosition()!!) / (5f - it)) } }

    private fun drag(from: String, to: String) {
        val target = spot(to)
        pickUp(spot(from))
        dragTo(target)
        touch { up() }
    }

    private fun assertNothingMoved() {
        rule.waitForIdle()
        assertEquals(emptyList<Long>(), stored().mapNotNull { it.folderId })
        rule.onNodeWithText("New folder").assertDoesNotExist()
        rule.onNodeWithText("Edit entry").assertDoesNotExist()
    }

    @Test fun dragOntoFoodAsksForName() {
        seed(listOf("Ribeye", "Coffee", "Salad"))
        drag("Salad", "Ribeye")
        rule.onNodeWithText("New folder").assertIsDisplayed()
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextInput("Dinner")
        tap("Create")
        await("Dinner")
        rule.onNode(hasText("Dinner") and hasText("200 Cal")).assertIsDisplayed()
        assertEquals(listOf("Ribeye", "Salad"), stored().filter { it.folderId != null }.map { it.name })
    }

    @Test fun cancelNamingMovesNothing() {
        seed(listOf("Ribeye", "Salad"))
        drag("Salad", "Ribeye")
        tap("Cancel")
        assertNothingMoved()
    }

    @Test fun dragIntoClosedFolder() {
        seed(listOf("Ribeye", "Salad"), folder = "Dinner", inside = listOf("Ribeye"))
        drag("Salad", "Dinner")
        await("Moved to Dinner")
        rule.waitUntilExactlyOneExists(hasText("Dinner") and hasText("200 Cal"), 10_000)
    }

    @Test fun dragOutThroughRemoveArea() {
        seed(listOf("Ribeye", "Salad"), folder = "Dinner", inside = listOf("Ribeye", "Salad"))
        tap("Dinner")
        await("Salad")
        val button = bounds(rule.onNode(hasText("+ Add food") and !androidx.compose.ui.test.hasContentDescription("Add food to Dinner")))
        pickUp(spot("Salad"))
        dragTo(spot("Salad") + Offset(0f, 30f))
        rule.onNodeWithText("Remove from folder").assertIsDisplayed()
        assertEquals(button, bounds(rule.onNodeWithText("Remove from folder")))
        dragTo(button.center)
        touch { up() }
        await("Removed from Dinner")
        assertEquals(listOf("Ribeye"), stored().filter { it.folderId != null }.map { it.name })
        rule.onNodeWithText("Remove from folder").assertDoesNotExist()
    }

    @Test fun removeAreaOnlyShowsForFolderFoods() {
        seed(listOf("Ribeye", "Salad"))
        pickUp(spot("Salad"))
        dragTo(spot("Salad") + Offset(0f, 30f))
        rule.onNodeWithText("Remove from folder").assertDoesNotExist()
        touch { up() }
        assertNothingMoved()
    }

    private val many = (1..20).map { "Food $it" }

    @Test fun swipeStillScrolls() {
        seed(many)
        val from = spot("Food 5")
        touch { down(from); repeat(10) { moveBy(Offset(0f, -60f)) }; up() }
        rule.waitForIdle()
        rule.onNodeWithText("Food 1").assertDoesNotExist()
        assertNothingMoved()
    }

    @Test fun longPressWithoutMovingDoesNothing() {
        seed(listOf("Ribeye", "Salad"))
        pickUp(spot("Salad"))
        touch { up() }
        assertNothingMoved()
        tap("Salad") // and the row still works afterwards
        rule.onNodeWithText("Edit entry").assertIsDisplayed()
    }

    @Test fun holdingPlusDoesNotStartADrag() {
        seed(listOf("Ribeye", "Salad"))
        val target = spot("Ribeye")
        pickUp(bounds(rule.onNodeWithContentDescription("One more Salad")).center)
        dragTo(target)
        touch { up() }
        assertNothingMoved()
    }

    @Test fun cancelledDragChangesNothing() {
        seed(listOf("Ribeye", "Salad"), folder = "Dinner", inside = listOf("Ribeye"))
        val target = spot("Dinner")
        pickUp(spot("Salad"))
        dragTo(target)
        touch { cancel() }
        rule.waitForIdle()
        assertEquals(listOf("Ribeye"), stored().filter { it.folderId != null }.map { it.name })
        drag("Salad", "Dinner") // nothing is stuck
        await("Moved to Dinner")
    }

    @Test fun secondFingerCancels() {
        seed(listOf("Ribeye", "Salad"), folder = "Dinner", inside = listOf("Ribeye"))
        val target = spot("Dinner")
        pickUp(spot("Salad"))
        dragTo(target)
        touch { down(1, Offset(300f, 900f)); up(1); up(0) }
        rule.waitForIdle()
        assertEquals(listOf("Ribeye"), stored().filter { it.folderId != null }.map { it.name })
    }

    @Test fun holdingNearTheEdgeScrolls() {
        seed(many)
        val bottom = bounds(rule.onNodeWithText("+ Add food")).top - 40f
        pickUp(spot("Food 1"))
        dragTo(Offset(200f, bottom))
        rule.mainClock.advanceTimeBy(20_000)
        rule.onNodeWithText("Food 20").assertIsDisplayed()
        dragTo(spot("Food 20"))
        touch { up() }
        rule.onNodeWithText("New folder").assertIsDisplayed()
        tap("Create")
        await("Folder created")
        assertEquals(listOf("Food 1", "Food 20"), stored().filter { it.folderId != null }.map { it.name })
    }

    /** It would cover the remove area. */
    @Test fun undoMessageHidesWhenADragStarts() {
        seed(listOf("Ribeye", "Salad"), folder = "Dinner", inside = listOf("Ribeye"))
        drag("Salad", "Dinner")
        await("Moved to Dinner")
        tap("Dinner")
        await("Salad")
        pickUp(spot("Salad"))
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Moved to Dinner").assertDoesNotExist()
        touch { up() }
    }

    @Test fun droppingBelowTheRemoveAreaCounts() {
        seed(listOf("Ribeye", "Salad"), folder = "Dinner", inside = listOf("Ribeye", "Salad"))
        tap("Dinner")
        await("Salad")
        pickUp(spot("Salad"))
        dragTo(bounds(rule.onRoot()).bottomCenter - Offset(0f, 20f))
        touch { up() }
        await("Removed from Dinner")
    }
}
