package app.caloriecount.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Sex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The suggested goal under Daily goal in Settings, and the way to its details screen and back. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class GoalSuggestionUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as CalorieApp).container
    private val today = LocalDate.now()
    private val person = BodyDetails(66, today.minusYears(31), Sex.MALE, ActivityLevel.LIGHT, Pace.ONE)
    private val goalField get() = rule.onNode(hasText("Daily goal (Calories)") and hasSetTextAction())

    /** The settings file outlives each test. */
    @After fun reset() {
        val c = container
        runBlocking(Dispatchers.IO) {
            c.settings.setBodyDetails(null)
            c.db.weightDao().deleteAll()
            c.db.goalDao().deleteAll()
        }
    }

    private fun seed(details: BodyDetails?, weightLb: Double?, goal: Int? = null) {
        val c = container
        runBlocking(Dispatchers.IO) {
            c.settings.setBodyDetails(details)
            if (weightLb != null) c.weights.add(today, 400, weightLb)
            if (goal != null) c.goals.setGoal(goal)
        }
        tab("Settings")
    }

    private fun tab(label: String) {
        rule.onNode(hasText(label) and hasClickAction()).performClick()
        rule.waitForIdle()
    }

    private fun await(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()
    private fun assertNoUseButton() = rule.onNode(hasText("Use ", substring = true)).assertDoesNotExist()

    private fun openDetails() {
        seed(null, null)
        await("Suggest a goal")
        tap("Suggest a goal")
        await("Pace (lb a week)")
    }

    private fun awaitSettings() {
        await("Daily goal (Calories)")
        rule.waitForIdle()
        rule.onNode(hasText("Pace (lb a week)")).assertDoesNotExist()
    }

    @Test fun withoutAWeighIn() {
        seed(person, null)
        await("Log your weight to get a suggestion.")
        await("Change details")
        assertNoUseButton()
    }

    @Test fun suggestionReplacesUnsavedText() {
        seed(person, 169.3)
        await("Suggested: 1,790 to lose 1 lb a week")
        goalField.performTextReplacement("1900")
        tap("Use 1,790")
        await("Your goal matches the suggestion.")
        goalField.assert(hasText("1790"))
        await("✓ Saved")
        await("Change details")
        assertNoUseButton()
    }

    @Test fun usingItOnTheDetailsScreenClearsAnOldError() {
        val error = "Enter a goal between 500 and 10,000 Calories."
        seed(person, 169.3)
        await("Use 1,790")
        goalField.performTextReplacement("300")
        tap("Save goal")
        await(error)
        tap("Change details")
        await("Pace (lb a week)")
        await("Use 1,790")
        tap("Use 1,790")
        await("✓ Using 1,790")
        rule.onNode(hasContentDescription("Back")).performClick()
        awaitSettings()
        goalField.assert(hasText("1790"))
        rule.onNode(hasText(error)).assertDoesNotExist()
    }

    @Test fun matchingGoal() {
        seed(person, 169.3, goal = 1790)
        await("Your goal matches the suggestion.")
        assertNoUseButton()
    }

    @Test fun minimumSaysWhy() {
        seed(person.copy(pace = Pace.TWO), 169.3)
        await("Suggested: 1,500")
        await("1,500 is the lowest we suggest, so you'd lose less than 2 lb a week.")
        await("Use 1,500")
    }

    @Test fun noSafeCut() {
        seed(BodyDetails(60, today.minusYears(76), Sex.FEMALE, ActivityLevel.SEDENTARY, Pace.ONE), 100.0)
        await("There's no safe cut to suggest at your size and activity.")
        await("Change details")
        assertNoUseButton()
    }

    @Test fun tooOld() {
        seed(person.copy(birthday = today.minusYears(81)), 169.3)
        await("This works for ages 20 to 80.")
        await("Change details")
        assertNoUseButton()
    }

    @Test fun detailsBelongToSettingsAndTheArrowGoesBack() {
        openDetails()
        rule.onNode(hasText("Settings") and hasClickAction()).assertIsSelected()
        rule.onNode(hasContentDescription("Back")).performClick()
        awaitSettings()
    }

    @Test fun systemBackGoesToSettings() {
        openDetails()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        awaitSettings()
    }

    @Test fun settingsTabClosesTheDetails() {
        openDetails()
        tab("Settings")
        awaitSettings()
    }

    @Test fun settingsShowsSettingsAfterAnotherTab() {
        openDetails()
        tab("Today")
        tab("Settings")
        awaitSettings()
    }
}
