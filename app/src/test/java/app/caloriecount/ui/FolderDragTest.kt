package app.caloriecount.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.click
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.DayOrder
import app.caloriecount.domain.ItemRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    private fun seed(foods: List<String>, folder: String? = null, inside: List<String> = emptyList(), shows: String = folder ?: foods.first()) {
        val container = (rule.activity.application as CalorieApp).container
        runBlocking(Dispatchers.IO) {
            val rows = container.days.addEntries(LocalDate.now(), foods.map { NewEntry(it, 100) }, EntrySource.MANUAL)
            if (folder != null) container.folders.create(folder, rows.filter { it.name in inside }.map { it.id })
        }
        await(shows)
    }

    private fun stored(): List<FoodEntry> {
        val container = (rule.activity.application as CalorieApp).container
        return runBlocking(Dispatchers.IO) { container.days.observeDay(LocalDate.now()).first().entries }
    }

    private fun await(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)
    /** Presses on the first line, so a food row opens rather than its amount buttons being hit (they sit mid-row when the handle is on the left). */
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performTouchInput { click(Offset(centerX, minOf(centerY, 40f))) }
    private fun bounds(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInRoot

    /** The middle of a row, away from the buttons: where a drop groups. */
    private fun spot(text: String): Offset = bounds(rule.onNode(hasText(text) and hasClickAction())).let { Offset(it.left + 200f, it.center.y) }
    /** On a food's name line, away from the buttons: where a finger would rest to press or scroll. */
    private fun nameLine(text: String): Offset = bounds(rule.onNode(hasText(text) and hasClickAction())).let { Offset(it.left + 200f, it.top + 40f) }
    /** Just inside a row's top edge: where a drop inserts above it. */
    private fun topEdge(text: String): Offset = bounds(rule.onNode(hasText(text) and hasClickAction())).let { Offset(it.left + 200f, it.top + 6f) }
    private fun handle(name: String): Offset = bounds(rule.onNodeWithContentDescription("Reorder or group $name")).center
    private fun touch(block: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) = rule.onRoot().performTouchInput(block)

    /** Puts a finger on [name]'s drag handle. */
    private fun pickUp(name: String) {
        touch { down(handle(name)) }
        rule.waitForIdle()
    }

    /** A long press anywhere, as used to start a drag before there were handles. */
    private fun press(at: Offset) {
        touch { down(at); advanceEventTime(700); move() }
        rule.mainClock.advanceTimeBy(700)
    }

    private fun dragTo(to: Offset) = touch { repeat(5) { moveBy((to - currentPosition()!!) / (5f - it)) } }

    private fun drag(from: String, to: Offset) {
        pickUp(from)
        dragTo(to)
        touch { up() }
    }

    private fun drag(from: String, to: String) = drag(from, spot(to))

    private fun order(): DayOrder {
        val container = (rule.activity.application as CalorieApp).container
        rule.waitForIdle()
        return runBlocking(Dispatchers.IO) { container.order.current(LocalDate.now()) }
    }

    private fun id(name: String) = stored().single { it.name == name }.id

    private fun assertNothingMoved() {
        rule.waitForIdle()
        assertEquals(emptyList<Long>(), stored().mapNotNull { it.folderId })
        rule.onNodeWithText("New folder").assertDoesNotExist()
        rule.onNodeWithText("Edit entry").assertDoesNotExist()
    }

    @Test fun handleDragToMiddleMakesFolder() {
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
        pickUp("Salad")
        dragTo(handle("Salad") + Offset(0f, 60f)) // past the touch slop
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
        pickUp("Salad")
        dragTo(handle("Salad") + Offset(0f, 60f)) // past the touch slop
        rule.onNodeWithText("Remove from folder").assertDoesNotExist()
        touch { up() }
        assertNothingMoved()
    }

    private val many = (1..20).map { "Food $it" }

    @Test fun scrollingFromRowDoesNotDrag() {
        seed(many)
        val before = order()
        val from = nameLine("Food 5")
        touch { down(from); repeat(10) { moveBy(Offset(0f, -60f)) }; up() }
        rule.waitForIdle()
        rule.onNodeWithText("Food 1").assertDoesNotExist()
        assertNothingMoved()
        assertEquals(before, order())
    }

    @Test fun longPressOnRowDoesNothing() {
        seed(listOf("Ribeye", "Salad"))
        val before = order()
        val target = spot("Ribeye")
        press(nameLine("Salad"))
        dragTo(target)
        touch { up() }
        assertNothingMoved()
        assertEquals(before, order())
        tap("Salad") // and the row still works afterwards
        rule.onNodeWithText("Edit entry").assertIsDisplayed()
    }

    @Test fun tapOnHandleDoesNothing() {
        seed(listOf("Ribeye", "Salad"))
        val before = order()
        pickUp("Salad")
        touch { up() }
        assertNothingMoved()
        assertEquals(before, order())
    }

    @Test fun holdingPlusDoesNotStartADrag() {
        seed(listOf("Ribeye", "Salad"))
        val target = spot("Ribeye")
        press(bounds(rule.onNodeWithContentDescription("One more Salad")).center)
        dragTo(target)
        touch { up() }
        assertNothingMoved()
    }

    @Test fun cancelledDragChangesNothing() {
        seed(listOf("Ribeye", "Salad"), folder = "Dinner", inside = listOf("Ribeye"))
        val target = spot("Dinner")
        pickUp("Salad")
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
        pickUp("Salad")
        dragTo(target)
        touch { down(1, Offset(300f, 900f)); up(1); up(0) }
        rule.waitForIdle()
        assertEquals(listOf("Ribeye"), stored().filter { it.folderId != null }.map { it.name })
    }

    @Test fun holdingNearTheEdgeScrolls() {
        seed(many)
        val bottom = bounds(rule.onNodeWithText("+ Add food")).top - 40f
        pickUp("Food 1")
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

    /** It would cover foods and folders to drop on. */
    @Test fun undoMessageHidesWhenADragStarts() {
        seed(listOf("Ribeye", "Salad"), folder = "Dinner", inside = listOf("Ribeye"))
        drag("Salad", "Dinner")
        await("Moved to Dinner")
        tap("Dinner")
        await("Salad")
        pickUp("Salad")
        dragTo(handle("Salad") + Offset(0f, 60f))
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Moved to Dinner").assertDoesNotExist()
        touch { up() }
    }

    @Test fun droppingBelowTheRemoveAreaCounts() {
        seed(listOf("Ribeye", "Salad"), folder = "Dinner", inside = listOf("Ribeye", "Salad"))
        tap("Dinner")
        await("Salad")
        pickUp("Salad")
        dragTo(bounds(rule.onRoot()).bottomCenter - Offset(0f, 20f))
        touch { up() }
        await("Removed from Dinner")
    }

    /** Otherwise resting a finger on a row would throw away the Undo for a deleted food. */
    @Test fun undoMessageStaysWhenNothingCouldBeRemoved() {
        seed(listOf("Ribeye", "Salad", "Coffee"), folder = "Dinner", inside = listOf("Ribeye"))
        drag("Salad", "Dinner")
        await("Moved to Dinner")
        tap("Dinner")
        await("Salad")
        pickUp("Salad") // in a folder, but not moved
        rule.mainClock.advanceTimeBy(1_000)
        touch { up() }
        rule.onNodeWithText("Moved to Dinner").assertIsDisplayed()
        pickUp("Coffee") // moved, but not in a folder
        dragTo(handle("Coffee") + Offset(0f, 40f))
        rule.mainClock.advanceTimeBy(1_000)
        touch { up() }
        rule.onNodeWithText("Moved to Dinner").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w800dp-h360dp-xhdpi")
    fun middleOfAShortListDoesNotScroll() {
        seed(many, shows = "2,000 Cal")
        val top = bounds(rule.onNodeWithContentDescription("Previous day")).bottom
        val bottom = bounds(rule.onNodeWithText("+ Add food")).top
        fun visible() = many.filter { name ->
            rule.onAllNodesWithText(name).fetchSemanticsNodes().any { it.boundsInRoot.run { this.bottom > top && this.top < bottom && height > 0 } }
        }
        // Scroll to the middle of the day, then pick up whichever food is under the finger.
        val at = Offset(600f, (top + bottom) / 2)
        repeat(4) {
            touch { down(at + Offset(0f, 60f)); repeat(5) { moveBy(Offset(0f, -40f)) }; advanceEventTime(300); move(); up() }
            rule.waitForIdle()
        }
        // The handle nearest the finger.
        val grip = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Reorder or group", substring = true))
            .fetchSemanticsNodes().map { it.boundsInRoot.center }.minBy { kotlin.math.abs(it.y - at.y) }
        touch { down(grip) }
        dragTo(grip + Offset(-200f, 0f))
        val before = visible()
        assertTrue("the list scrolled away while the food was held in the middle", before.isNotEmpty())
        rule.mainClock.advanceTimeBy(3_000)
        assertEquals(before, visible())
        touch { cancel() }
    }

    /** The list scrolls on to the blank space after the last food, so that's where the finger is when it stops. */
    @Test fun holdingAtTheBottomThenLettingGoMovesToTheEnd() {
        seed(many, shows = "2,000 Cal")
        val first = many.first()
        pickUp(first)
        val from = handle(first)
        dragTo(Offset(from.x + 200f, bounds(rule.onNodeWithText("+ Add food")).top - 60f))
        rule.mainClock.advanceTimeBy(10_000)
        rule.waitForIdle()
        touch { up() }
        rule.waitUntil(10_000) { order().top.last() == ItemRef.Food(id(first)) }
        assertEquals((many.drop(1) + first).map { ItemRef.Food(id(it)) }, order().top)
        assertNothingMoved()
    }

    /** Below a list that fits the screen there's nothing to drop on. */
    @Test fun lettingGoBelowAShortListMovesNothing() {
        seed(listOf("Apple", "Bread", "Cheese"), shows = "Cheese")
        val before = order()
        drag("Apple", bounds(rule.onNode(hasText("Cheese") and hasClickAction())).let { Offset(it.left + 200f, it.bottom + 60f) })
        assertEquals(before, order())
        assertNothingMoved()
    }

    @Test fun handleDragToTopEdgeReorders() {
        seed(listOf("Apple", "Bread", "Cheese"), shows = "Cheese")
        drag("Cheese", topEdge("Apple"))
        rule.waitUntil(10_000) { order().top.firstOrNull() == ItemRef.Food(id("Cheese")) }
        assertEquals(listOf("Cheese", "Apple", "Bread").map { ItemRef.Food(id(it)) }, order().top)
        assertEquals(listOf(0, 1, 2), listOf("Cheese", "Apple", "Bread").map { n -> stored().single { it.name == n }.position })
        assertNothingMoved() // a plain move, no folder and no dialog
        rule.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test fun dragIntoOpenFolderBetweenFoods() {
        seed(listOf("Ribeye", "Salad", "Coffee"), folder = "Dinner", inside = listOf("Ribeye", "Salad"))
        tap("Dinner")
        await("Salad")
        drag("Coffee", topEdge("Salad"))
        await("Moved to Dinner")
        val dinner = stored().single { it.name == "Ribeye" }.folderId!!
        assertEquals(dinner, stored().single { it.name == "Coffee" }.folderId)
        assertEquals(listOf("Ribeye", "Coffee", "Salad").map { id(it) }, order().inFolders.getValue(dinner))
    }

    @Test fun dragFolderReordersMainList() {
        seed(listOf("Apple", "Bread", "Cheese"), folder = "Dinner", inside = listOf("Cheese"))
        val dinner = stored().single { it.name == "Cheese" }.folderId!!
        assertEquals(ItemRef.Folder(dinner), order().top.last())
        drag("Dinner", topEdge("Apple"))
        rule.waitUntil(10_000) { order().top.firstOrNull() == ItemRef.Folder(dinner) }
        assertEquals(listOf(ItemRef.Folder(dinner), ItemRef.Food(id("Apple")), ItemRef.Food(id("Bread"))), order().top)
        assertEquals(listOf(id("Cheese")), order().inFolders.getValue(dinner))
    }

    @Test fun draggingAFolderOverAFoodNeverGroups() {
        seed(listOf("Apple", "Bread"), folder = "Dinner", inside = listOf("Bread"))
        drag("Dinner", spot("Apple"))
        rule.waitForIdle()
        rule.onNodeWithText("New folder").assertDoesNotExist()
        assertEquals(null, stored().single { it.name == "Apple" }.folderId)
    }

    @Test fun moveUpActionReorders() {
        seed(listOf("Apple", "Bread", "Cheese"), shows = "Cheese")
        rule.onNode(hasText("Cheese") and hasClickAction()).performCustomAccessibilityActionWithLabel("Move up")
        rule.waitUntil(10_000) { order().top.getOrNull(1) == ItemRef.Food(id("Cheese")) }
        assertEquals(listOf("Apple", "Cheese", "Bread").map { ItemRef.Food(id(it)) }, order().top)
        rule.onNode(hasText("Apple") and hasClickAction()).performCustomAccessibilityActionWithLabel("Move down")
        rule.waitUntil(10_000) { order().top.firstOrNull() == ItemRef.Food(id("Cheese")) }
        assertEquals(listOf("Cheese", "Apple", "Bread").map { ItemRef.Food(id(it)) }, order().top)
    }

    @Test fun scrollPositionIsKept() {
        seed(many)
        touch { down(Offset(300f, 1200f)); repeat(10) { moveBy(Offset(0f, -60f)) }; up() }
        rule.waitForIdle()
        rule.onNodeWithText("Food 1").assertDoesNotExist()
        tap("Trends")
        tap("Today")
        rule.onNodeWithText("Goal: 2,000").assertDoesNotExist()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        rule.waitUntil(10_000) { rule.onAllNodes(hasContentDescription("Delete Food", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Goal: 2,000").assertDoesNotExist()
    }
}
