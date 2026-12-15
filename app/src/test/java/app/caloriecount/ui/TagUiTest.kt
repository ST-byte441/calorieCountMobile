package app.caloriecount.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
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
class TagUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun await(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)
    private fun awaitGone(text: String) = rule.waitUntilDoesNotExist(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
    private fun scrollTap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()

    @Test fun addTagFromGridShowsInSettings() {
        tap("Settings")
        scrollTap("Add tag")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextInput("Pasta")
        rule.onNodeWithContentDescription("Emoji 🍝").performClick()
        tap("Save")
        await("🍝 Pasta")
    }

    @Test fun editDialogSetsTagAndRowShowsEmoji() {
        val container = (rule.activity.application as CalorieApp).container
        runBlocking(Dispatchers.IO) {
            container.days.addEntries(LocalDate.now(), listOf(NewEntry("Latte", 190)), EntrySource.MANUAL)
        }
        await("Latte")
        tap("Latte")
        await("Edit entry")
        tap("None")
        tap("☕ Coffee & tea")
        tap("Save")
        await("☕ Latte")
    }
}
