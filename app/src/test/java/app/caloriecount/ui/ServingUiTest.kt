package app.caloriecount.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.domain.Serving
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
}
