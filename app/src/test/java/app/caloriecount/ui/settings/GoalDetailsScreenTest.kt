package app.caloriecount.ui.settings

import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import app.caloriecount.MainActivity
import app.caloriecount.data.GoalRepository
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Sex
import app.caloriecount.domain.Today
import app.caloriecount.settings.SettingsStore
import app.caloriecount.ui.theme.CalorieTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class GoalDetailsScreenTest {
    @get:Rule(order = 0) val tmp = TemporaryFolder()
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    private val date = LocalDate.of(2026, 12, 26)
    private val person = BodyDetails(66, LocalDate.of(1995, 3, 4), Sex.MALE, ActivityLevel.LIGHT, Pace.ONE)
    private var backs = 0

    private fun open(details: BodyDetails?, weightLb: Double?) {
        val db = Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).allowMainThreadQueries().build()
        val store = SettingsStore(PreferenceDataStoreFactory.create { File(tmp.root, "s.preferences_pb") })
        val weights = WeightRepository(db)
        runBlocking(Dispatchers.IO) {
            store.setBodyDetails(details)
            if (weightLb != null) weights.add(date, 400, weightLb)
        }
        val today = Today { date }
        val vm = GoalDetailsViewModel(store, weights, GoalRepository(db, today), today)
        rule.runOnUiThread { rule.activity.setContent { CalorieTheme { GoalDetailsScreen(vm, onBack = { backs++ }) } } }
        // The title shows before the saved details have loaded, so wait for a field.
        await("Birthday")
    }

    private fun await(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 10_000)

    @Test fun showsTheNumbersAndUsesTheSuggestion() {
        open(person, 169.3)
        await("Use 1,790")
        for (text in listOf(
            "Mar 4, 1995 (31)", "169.3 lb, latest weigh-in", "Exercise 1-3 times/week",
            "27.3 Overweight", "114.6-154.9 lb", "1,666", "2,290", "1,790", "Estimates for adults, not medical advice.",
        )) rule.onNodeWithText(text).performScrollTo()
        rule.onNodeWithText("Use 1,790").performScrollTo().performClick()
        await("✓ Using 1,790")
        rule.onNodeWithText("✓ Using 1,790").assertIsNotEnabled()
    }

    @Test fun asksForAWeighIn() {
        open(person, null)
        await("Log your weight to see your numbers.")
        rule.onNodeWithText("BMR").assertDoesNotExist()
    }

    @Test fun reasonReplacesTheButtonWithoutASafeCut() {
        open(BodyDetails(60, LocalDate.of(1950, 1, 1), Sex.FEMALE, ActivityLevel.SEDENTARY, Pace.ONE), 100.0)
        await("There's no safe cut to suggest at your size and activity.")
        rule.onNodeWithText("Suggested goal").assertDoesNotExist()
        rule.onNode(hasText("Use ", substring = true)).assertDoesNotExist()
    }

    @Test fun activityIsPickedFromAList() {
        open(person, 169.3)
        rule.onNodeWithText("Exercise 1-3 times/week").performScrollTo().performClick()
        await("Intense exercise: 45-120 minutes with a raised heart rate.")
        rule.onNodeWithText("Sedentary: little or no exercise").performClick()
        await("Use 1,500")
        await("1,500 is the lowest we suggest, so you'd lose less than 1 lb a week.")
    }

    @Test fun birthdayIsTyped() {
        open(null, null)
        rule.onNodeWithText("Birthday").performScrollTo().performClick()
        await("OK")
        rule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("03041995")
        rule.onNodeWithText("OK").performClick()
        await("Mar 4, 1995 (31)")
    }

    @Test fun backCallsOnBack() {
        open(null, null)
        rule.onNode(hasContentDescription("Back")).performClick()
        assertEquals(1, backs)
    }
}
