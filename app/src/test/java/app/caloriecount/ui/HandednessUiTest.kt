package app.caloriecount.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.settings.Handedness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** The drag handle sits on the side away from the owner's thumb: left for right-handed (the default), right for left-handed. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class HandednessUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as CalorieApp).container

    /** The settings file outlives each test, so the next one would start left-handed. */
    @After fun backToRightHanded() {
        val settings = container.settings
        runBlocking(Dispatchers.IO) { settings.setHandedness(Handedness.RIGHT) }
    }

    /** Salad on its own, and Ribeye in the folder Dinner. */
    private fun seed() {
        val c = container
        runBlocking(Dispatchers.IO) {
            val rows = c.days.addEntries(LocalDate.now(), listOf(NewEntry("Salad", 150), NewEntry("Ribeye", 100)), EntrySource.MANUAL)
            c.folders.create("Dinner", rows.filter { it.name == "Ribeye" }.map { it.id })
        }
        rule.waitUntilExactlyOneExists(hasText("Dinner") and hasClickAction(), 10_000)
        rule.waitUntilExactlyOneExists(hasText("Salad") and hasClickAction(), 10_000)
    }

    private fun setHandedness(h: Handedness) {
        val s = container.settings
        runBlocking(Dispatchers.IO) { s.setHandedness(h) }
        rule.waitForIdle()
    }

    private fun stored(): List<FoodEntry> {
        val c = container
        return runBlocking(Dispatchers.IO) { c.days.observeDay(LocalDate.now()).first().entries }
    }

    private fun bounds(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInRoot
    private fun handle(name: String) = bounds(rule.onNodeWithContentDescription("Reorder or group $name"))
    private fun text(t: String) = bounds(rule.onNode(hasText(t), useUnmergedTree = true))
    private fun tap(t: String) = rule.onNode(hasText(t) and hasClickAction()).performClick()

    private fun assertHandleOnLeft() {
        assertTrue("Salad's handle is left of its name", handle("Salad").right <= text("Salad").left)
        assertTrue("Dinner's handle is left of its name", handle("Dinner").right <= text("Dinner").left)
    }

    private fun assertHandleOnRight() {
        assertTrue("Salad's handle is right of its calories", handle("Salad").left >= text("150 Cal").right)
        assertTrue("Dinner's handle is right of its menu", handle("Dinner").left >= bounds(rule.onNodeWithContentDescription("Options for Dinner")).right)
    }

    @Test fun rightHandedPutsHandleOnLeft() {
        seed()
        assertHandleOnLeft()
    }

    @Test fun leftHandedPutsHandleOnRight() {
        seed()
        setHandedness(Handedness.LEFT)
        assertHandleOnRight()
    }

    @Test fun switchingInSettingsUpdatesToday() {
        seed()
        assertHandleOnLeft()
        tap("Settings")
        rule.onNode(hasText("Left-handed") and hasClickAction()).performScrollTo().performClick()
        tap("Today")
        rule.waitUntilExactlyOneExists(hasText("Salad") and hasClickAction(), 10_000)
        assertHandleOnRight()
    }

    @Test fun leftHandedDragStillMoves() {
        seed()
        setHandedness(Handedness.LEFT)
        val before = stored().size
        val from = handle("Salad").center
        val to = bounds(rule.onNode(hasText("Dinner") and hasClickAction())).let { Offset(it.left + 200f, it.center.y) }
        rule.onRoot().performTouchInput {
            down(from)
            repeat(5) { moveBy((to - currentPosition()!!) / (5f - it)) }
            up()
        }
        rule.waitUntilExactlyOneExists(hasText("Moved to Dinner"), 10_000)
        val after = stored()
        assertEquals(before, after.size)
        val dinner = after.single { it.name == "Ribeye" }.folderId
        assertEquals(dinner, after.single { it.name == "Salad" }.folderId)
    }
}
