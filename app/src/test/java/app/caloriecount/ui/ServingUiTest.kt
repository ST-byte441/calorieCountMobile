package app.caloriecount.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.domain.Serving
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Test
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.text.TextLayoutResult
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class ServingUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun log(name: String, serving: Serving) {
        val days = (rule.activity.application as CalorieApp).container.days
        runBlocking(Dispatchers.IO) { days.addEntries(LocalDate.now(), listOf(NewEntry(name, serving)), EntrySource.MANUAL) }
        rule.waitUntilExactlyOneExists(hasText(name), 10_000)
    }

    private fun field(label: String) = rule.onNode(hasText(label) and hasSetTextAction())

    @Test fun totalUpdatesWhileTyping() {
        rule.onNodeWithText("+ Add food").performClick()
        rule.onNodeWithText("Enter calories").performClick()
        field("What did you eat?").performTextInput("Dumplings")
        field("Calories").performTextInput("500")
        field("Per").performTextInput("4")
        rule.onNodeWithText("= 125 Cal").assertIsDisplayed()
        field("You had").performTextInput("5")
        rule.onNodeWithText("= 625 Cal").assertIsDisplayed()
        field("You had").performTextReplacement("0")
        rule.onNodeWithText("Calories must be 0 to 20,000", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test fun errorSaysWhenOnlyTheTotalIsTooHigh() {
        rule.onNodeWithText("+ Add food").performClick()
        rule.onNodeWithText("Enter calories").performClick()
        field("Calories").performTextInput("500")
        field("You had").performTextInput("50")
        rule.onNodeWithText("The total can't be above 20,000 Cal.").assertIsDisplayed()
        rule.onNodeWithText("Calories must be 0 to 20,000", substring = true).assertDoesNotExist()
        field("Calories").performTextReplacement("20001")
        rule.onNodeWithText("Calories must be 0 to 20,000", substring = true).assertIsDisplayed()
    }

    @Test fun editDialogShowsLabelNumbers() {
        log("Dumplings", Serving(500, 4.0, 5.0))
        rule.onNodeWithText("Dumplings").performClick()
        field("Calories").assert(hasText("500"))
        field("Per").assert(hasText("4"))
        field("You had").assert(hasText("5"))
        rule.onNodeWithText("= 625 Cal").assertIsDisplayed()
        field("You had").performTextReplacement("0")
        rule.onNodeWithText("Save").assertIsNotEnabled()
        field("You had").performTextReplacement("6")
        rule.onNodeWithText("Save").assertIsEnabled().performClick()
        rule.waitUntilAtLeastOneExists(hasText("750 Cal"), 10_000)
    }

    @Test @Config(qualifiers = "w320dp-h480dp-xhdpi", fontScale = 1.3f)
    fun manualSaveReachableOnSmallScreen() {
        rule.onNodeWithText("+ Add food").performClick()
        rule.onNodeWithText("Enter calories").performScrollTo().performClick()
        rule.onNode(hasText("Save") and hasClickAction()).performScrollTo().assertIsDisplayed()
    }

    private fun button(description: String) = rule.onNodeWithContentDescription(description)

    /** The entry and the day total both show [text]. */
    private fun awaitTotals(text: String) = rule.waitUntilNodeCount(hasText(text), 2, 10_000)

    @Test fun plusAndMinusChangeTheEntry() {
        log("Coffee", Serving(5))
        awaitTotals("5 Cal")
        button("One more Coffee").performClick()
        awaitTotals("10 Cal")
        rule.onNode(hasText("2"), useUnmergedTree = true).assertIsDisplayed()
        button("One less Coffee").performClick()
        awaitTotals("5 Cal")
        rule.onNode(hasText("1"), useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Edit entry").assertDoesNotExist()
    }

    @Test fun minusIsDisabledAtOne() {
        log("Coffee", Serving(5))
        button("One less Coffee").assertIsNotEnabled()
        button("One more Coffee").assertIsEnabled()
    }

    @Test fun plusIsDisabledAtTheCap() {
        log("Feast", Serving(20000))
        button("One more Feast").assertIsNotEnabled()
    }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun rowFitsNarrowLargeText() {
        val name = "Chicken burrito bowl with rice, beans, cheese and guacamole"
        log(name, Serving(1250, 1.0, 12.5))
        for (d in listOf("One less $name", "One more $name", "Delete $name")) {
            button(d).assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
        val calories = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText("15,625 Cal") and hasAnyAncestor(hasClickAction()), useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(calories)
        assertEquals("the calories stay on one line", 1, calories.single().lineCount)
        rule.onNode(hasText("12 1/2"), useUnmergedTree = true).assertIsDisplayed()
    }

    /** The message covers the end of the list, so it must not wait for someone to tap Undo. */
    @Test fun undoMessageGoesAway() {
        log("Coffee", Serving(5))
        rule.onNodeWithText("+ Add food").performClick()
        rule.waitUntilNodeCount(hasText("Coffee"), 2, 10_000) // the entry and its suggestion
        rule.onAllNodesWithText("Coffee")[1].performClick()
        rule.waitUntilExactlyOneExists(hasText("Added"), 10_000)
        rule.mainClock.advanceTimeBy(12_000)
        rule.onNodeWithText("Added").assertDoesNotExist()
        button("Delete Coffee").performClick()
        rule.waitUntilExactlyOneExists(hasText("Deleted"), 10_000)
        rule.mainClock.advanceTimeBy(12_000)
        rule.onNodeWithText("Deleted").assertDoesNotExist()
    }

    private fun slash(label: String) = button("Add a slash to $label")

    @Test fun slashButtonTypesAFraction() {
        rule.onNodeWithText("+ Add food").performClick()
        rule.onNodeWithText("Enter calories").performClick()
        field("What did you eat?").performTextInput("Spicy chicken")
        field("Calories").performTextInput("1060")
        slash("You had").assertDoesNotExist()
        field("You had").performClick()
        slash("You had").assertIsNotEnabled()
        slash("Per").assertDoesNotExist()
        field("You had").performTextInput("1")
        slash("You had").performClick()
        slash("You had").assertIsNotEnabled()
        field("You had").performTextInput("3")
        field("You had").assert(hasText("1/3"))
        rule.onNodeWithText("= 353 Cal").assertIsDisplayed()
        rule.onNode(hasText("Save") and hasClickAction()).performScrollTo().performClick()

        awaitTotals("353 Cal")
        rule.onNode(hasText("1/3"), useUnmergedTree = true).assertIsDisplayed()
        button("One more Spicy chicken").performClick()
        rule.waitUntilExactlyOneExists(hasText("1 1/3"), 10_000)
        button("One less Spicy chicken").performClick()
        awaitTotals("353 Cal")
    }

    @Test fun editDialogTakesFractions() {
        log("Spicy chicken", Serving(1060))
        rule.onNodeWithText("Spicy chicken").performClick()
        field("You had").performTextInput("1")
        slash("You had").performClick()
        rule.onNodeWithText("Save").assertIsNotEnabled()
        field("You had").performTextInput("0")
        rule.onNodeWithText("Save").assertIsNotEnabled()
        field("You had").performTextReplacement("1/42")
        rule.onNodeWithText("= 25 Cal").assertIsDisplayed()
        rule.onNodeWithText("Save").performClick()
        awaitTotals("25 Cal")
        rule.onNodeWithText("Spicy chicken").performClick()
        field("You had").assert(hasText("1/42"))
    }

    /** The slash goes where the cursor is, and typing goes on after it. */
    @Test fun slashGoesAtTheCursor() {
        log("Pie", Serving(900))
        rule.onNodeWithText("Pie").performClick()
        field("You had").performTextInput("13")
        field("You had").performTextInputSelection(TextRange(1))
        slash("You had").performClick()
        field("You had").assert(hasText("1/3"))
        field("You had").performTextInput("2")
        field("You had").assert(hasText("1/23"))
    }
}
