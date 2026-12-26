package app.caloriecount.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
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

/** The messages with Undo on Today float over the list and leave "+ Add food" free. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class UndoMessageTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as CalorieApp).container

    private fun seed(vararg foods: String) {
        val days = container.days
        runBlocking(Dispatchers.IO) { days.addEntries(LocalDate.now(), foods.map { NewEntry(it, 100) }, EntrySource.MANUAL) }
        await(foods.first())
    }

    private fun stored(): List<String> {
        val days = container.days
        return runBlocking(Dispatchers.IO) { days.observeDay(LocalDate.now()).first().entries.map { it.name } }
    }

    private fun await(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)
    private fun bounds(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInRoot
    private fun row(name: String) = rule.onNode(hasText(name) and hasClickAction())
    private fun trash(name: String) = rule.onNodeWithContentDescription("Delete $name")
    /** The big button; an open folder has a "+ Add food" of its own, described with the folder's name. */
    private val addFood get() = rule.onNode(hasText("+ Add food") and hasContentDescription("Add food to", substring = true).not())

    /** Touches the screen where [node] is, so anything lying over it gets the tap instead. */
    private fun touch(node: SemanticsNodeInteraction) {
        val at = bounds(node).center
        rule.onRoot().performTouchInput { click(at) }
    }

    private fun delete(name: String) {
        touch(trash(name))
        await("Deleted")
        settle()
    }

    /** Lets the message finish appearing. */
    private fun settle() {
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
    }

    private fun assertClear(message: String) {
        val button = bounds(addFood)
        listOf(message, "Undo").forEach {
            val b = bounds(rule.onNodeWithText(it).assertIsDisplayed())
            assertTrue("\"$it\" $b covers the button $button", b.bottom <= button.top)
        }
    }

    private fun assertAddFoodOpens() {
        touch(addFood)
        await("Enter calories")
    }

    /** Drops [food] on [other] and names the folder they make. */
    private fun createFolder(food: String, other: String, name: String) {
        val from = bounds(rule.onNodeWithContentDescription("Reorder or group $food")).center
        val to = bounds(row(other)).let { Offset(it.left + 200f, it.center.y) }
        rule.onRoot().performTouchInput { down(from) }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { repeat(5) { moveBy((to - from) / 5f) }; up() }
        await("New folder")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextInput(name)
        touchInDialog("Create")
        await("Folder created")
        settle()
    }

    private fun touchInDialog(text: String) = rule.onNode(hasText(text) and hasClickAction()).performTouchInput { click() }

    private fun swipeToEnd() {
        repeat(8) {
            rule.onRoot().performTouchInput {
                val x = width / 2f
                down(Offset(x, height * 0.6f))
                repeat(10) { moveBy(Offset(0f, -height * 0.04f)) }
                advanceEventTime(300); move(); up()
            }
            rule.waitForIdle()
        }
    }

    @Test fun deletedMessageLeavesAddFoodClear() {
        seed("Eggs", "Toast")
        delete("Toast")
        assertClear("Deleted")
        assertAddFoodOpens()
    }

    @Test fun folderCreatedMessageLeavesAddFoodClear() {
        seed("Eggs", "Toast")
        createFolder("Toast", "Eggs", "Breakfast")
        assertClear("Folder created")
        assertAddFoodOpens()
    }

    @Test fun nothingMovesWithMessage() {
        seed("Eggs", "Toast", "Rice")
        fun places() = listOf(bounds(row("Eggs")), bounds(addFood))
        val before = places()
        delete("Rice")
        assertEquals(before, places())
        rule.mainClock.advanceTimeBy(12_000)
        rule.onNodeWithText("Deleted").assertDoesNotExist()
        assertEquals(before, places())
    }

    @Test fun lastFoodScrollsClearOfMessage() {
        val foods = List(30) { "Food ${it + 1}." }
        seed(*foods.toTypedArray())
        val first = foods.first { name -> runCatching { trash(name).assertIsDisplayed() }.isSuccess }
        delete(first)
        swipeToEnd()
        val last = foods.last { name -> runCatching { trash(name).assertIsDisplayed() }.isSuccess }
        rule.onNodeWithText("Deleted").assertIsDisplayed()
        assertTrue("$last is behind the message", bounds(trash(last)).bottom <= bounds(rule.onNodeWithText("Undo")).top)
        touch(trash(last))
        rule.waitUntil(10_000) { last !in stored() }
        assertEquals(foods - first - last, stored().sortedBy { foods.indexOf(it) })
    }

    @Test fun messageClearOnEmptyDay() {
        seed("Eggs")
        delete("Eggs")
        assertClear("Deleted")
        assertAddFoodOpens()
    }

    @Test fun longFolderNameStaysClear() {
        val name = "Sunday family dinner at the lake house with everyone"
        val foods = List(20) { "Food ${it + 1}." }
        val c = container
        runBlocking(Dispatchers.IO) {
            val rows = c.days.addEntries(LocalDate.now(), foods.map { NewEntry(it, 100) }, EntrySource.MANUAL)
            c.folders.create(name, listOf(rows.first().id))
        }
        await(name)
        val food = foods.drop(1).first { runCatching { trash(it).assertIsDisplayed() }.isSuccess }
        val from = bounds(rule.onNodeWithContentDescription("Reorder or group $food")).center
        val to = bounds(row(name)).let { Offset(it.left + 200f, it.center.y) }
        rule.onRoot().performTouchInput { down(from) }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { repeat(5) { moveBy((to - from) / 5f) }; up() }
        await("Moved to $name")
        settle()
        assertClear("Moved to $name")
        swipeToEnd()
        val last = foods.last { runCatching { trash(it).assertIsDisplayed() }.isSuccess }
        assertTrue("$last is behind the message", bounds(trash(last)).bottom <= bounds(rule.onNodeWithText("Moved to $name")).top)
    }

    @Test @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun smallScreenKeepsBothTappable() {
        seed("Eggs", "Toast")
        val name = listOf("Eggs", "Toast").first { runCatching { trash(it).assertIsDisplayed() }.isSuccess }
        delete(name)
        assertClear("Deleted")
        touch(rule.onNodeWithText("Undo"))
        rule.waitUntil(10_000) { name in stored() }
        rule.onNodeWithText("Deleted").assertDoesNotExist()
        assertAddFoodOpens()
    }
}
