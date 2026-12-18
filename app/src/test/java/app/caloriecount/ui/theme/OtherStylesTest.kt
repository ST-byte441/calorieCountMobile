package app.caloriecount.ui.theme

import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.Serving
import app.caloriecount.ui.nav.AppNav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** The style choices Compact Modern doesn't use, turned on together in a made-up theme. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class OtherStylesTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val over = Color(0xFFFFD7D2)
    private val testTheme = CompactModern.copy(
        style = CompactModern.style.copy(
            background = Brush.verticalGradient(listOf(Color(0xFFDDE4FF), Color(0xFFE9DDFB))),
            totals = TotalsStyle.Card(
                fill = Brush.horizontalGradient(listOf(Color(0xFF7B5BB0), Color(0xFF5B2A9D))),
                content = Color.White, bar = Color.White, track = Color(0xFFA58BCB), over = over,
            ),
            rows = RowStyle.Cards(Color.White),
            amount = AmountStyle.TONAL_BUTTONS,
            rowAction = RowAction.MENU,
            addButton = Brush.horizontalGradient(listOf(Color(0xFF5B6CF0), Color(0xFF7A55D8))),
        ),
    )

    private val container get() = (rule.activity.application as CalorieApp).container

    @Before fun useTestTheme() {
        rule.runOnUiThread { rule.activity.setContent { CalorieTheme(testTheme) { AppNav() } } }
        rule.waitForIdle()
    }

    private fun log(name: String, serving: Serving = Serving(5)) {
        val days = container.days
        runBlocking(Dispatchers.IO) { days.addEntries(LocalDate.now(), listOf(NewEntry(name, serving)), EntrySource.MANUAL) }
        await(name)
    }

    private fun stored(): List<FoodEntry> {
        val days = container.days
        return runBlocking(Dispatchers.IO) { days.observeDay(LocalDate.now()).first().entries }
    }

    private fun await(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
    private fun button(description: String) = rule.onNodeWithContentDescription(description)

    @Test fun menuEditsMovesAndDeletes() {
        log("Coffee")
        button("Delete Coffee").assertDoesNotExist()

        button("Options for Coffee").performClick()
        tap("Edit")
        await("Edit entry")
        tap("Cancel")

        button("Options for Coffee").performClick()
        tap("Move to folder")
        await("New folder")
        tap("Cancel")

        button("Options for Coffee").performClick()
        tap("Delete")
        await("Deleted")
        rule.waitUntil(10_000) { stored().isEmpty() }
        tap("Undo")
        rule.waitUntil(10_000) { stored().isNotEmpty() }
        assertEquals(listOf("Coffee"), stored().map { it.name })
    }

    @Test fun amountButtonsWork() {
        log("Coffee")
        button("One less Coffee").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        button("One more Coffee").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        rule.waitUntilNodeCount(hasText("10 Cal"), 2, 10_000) // the food and the day
    }

    @Test fun dragIntoAFolderWorks() {
        val c = container
        runBlocking(Dispatchers.IO) {
            val rows = c.days.addEntries(LocalDate.now(), listOf(NewEntry("Salad", 150), NewEntry("Ribeye", 100)), EntrySource.MANUAL)
            c.folders.create("Dinner", rows.filter { it.name == "Ribeye" }.map { it.id })
        }
        await("Dinner")
        await("Salad")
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
        assertEquals(1, after.map { it.folderId }.distinct().size)
        assertEquals(false, after.any { it.folderId == null })
    }

    @Test fun cardColorsAreUsedWhenOver() {
        log("Feast", Serving(20000))
        rule.waitForIdle()
        val bar = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNode().boundsInRoot
        assertEquals(over, rule.onRoot().captureToImage().toPixelMap()[bar.center.x.toInt(), bar.center.y.toInt()])
    }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun fitsNarrowLargeText() {
        val name = "Chicken burrito bowl with rice, beans, cheese and guacamole"
        log(name, Serving(1250, 1.0, 12.5))
        for (d in listOf("One less $name", "One more $name", "Options for $name")) {
            button(d).assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
    }
}
