package app.caloriecount.ui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.caloriecount.MainActivity
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The save buttons must show whether the value in the box is the stored one. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class GoalSaveFeedbackTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun openSettings() {
        rule.onNode(hasText("Settings") and hasClickAction()).performClick()
    }

    private fun type(field: String, value: String) =
        rule.onNode(hasText(field) and hasSetTextAction()).performTextReplacement(value)

    private fun awaitText(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)

    @Test fun dailyGoalShowsSavedOnlyWhenStored() {
        rule.onNodeWithText("✓ Saved").assertIsNotEnabled()
        type("Daily goal (Calories)", "1800")
        rule.onNodeWithText("Save goal").assertIsEnabled().performClick()
        awaitText("✓ Saved")
        type("Daily goal (Calories)", "1900")
        rule.onNodeWithText("Save goal").assertIsEnabled()
    }

    @Test fun invalidGoalIsNotShownAsSaved() {
        type("Daily goal (Calories)", "300")
        rule.onNodeWithText("Save goal").performClick()
        val error = "Enter a goal between 500 and 10,000 Calories."
        awaitText(error)
        rule.onNodeWithText("Save goal").assertIsEnabled()
        type("Daily goal (Calories)", "2000")
        rule.onNodeWithText(error).assertDoesNotExist()
        rule.onNodeWithText("✓ Saved").assertIsNotEnabled()
    }

    @Test fun goalWeightShowsSavedAndCleared() {
        rule.onNodeWithText("✓ No goal weight set").assertIsNotEnabled()
        type("Goal weight (lb, optional)", "175.54") // stored as typed, shown with one decimal
        rule.onNodeWithText("Save goal weight").assertIsEnabled().performClick()
        rule.waitUntilNodeCount(hasText("✓ Saved"), 2, 10_000)
        type("Goal weight (lb, optional)", "")
        rule.onNodeWithText("Save goal weight").assertIsEnabled().performClick()
        awaitText("✓ No goal weight set")
    }
}
