package app.caloriecount.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextReplacement
import app.caloriecount.settings.Handedness
import kotlinx.coroutines.flow.first
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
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
        scrollTap("Manage tags")
        await("Add group")
        tap("Entrees")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("+ Add to Entrees"))
        tap("+ Add to Entrees")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextInput("Udon")
        rule.onNodeWithContentDescription("Emoji 🍝").performClick()
        tap("Save")
        await("🍝 Udon")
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
        scrollTap("☕ Coffee & tea")
        tap("Save")
        rule.waitUntilExactlyOneExists(hasText("☕") and hasText("Latte") and hasClickAction(), 10_000)
    }
    private val container get() = (rule.activity.application as CalorieApp).container

    /** The settings file outlives each test, so the next one would start left-handed. */
    @After fun backToRightHanded() {
        val settings = container.settings
        runBlocking(Dispatchers.IO) { settings.setHandedness(Handedness.RIGHT) }
    }

    @Test fun editTagInsidePopupKeepsPopupOpen() {
        tap("Settings")
        scrollTap("Manage tags")
        await("Add group")
        tap("Beverages")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("☕ Coffee & tea"))
        tap("☕ Coffee & tea")
        await("Edit tag")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextReplacement("Coffee")
        tap("Save")
        await("☕ Coffee")
        rule.onNodeWithContentDescription("Close").assertIsDisplayed()
    }

    @Test fun closeReturnsToSettings() {
        tap("Settings")
        scrollTap("Manage tags")
        await("Add group")
        rule.onNodeWithContentDescription("Close").performClick()
        awaitGone("Add group")
        rule.onNode(hasText("Manage tags") and hasClickAction()).assertExists()
    }

    @Test fun addGroupStaysVisibleWithManyTags() {
        val tags = container.tags
        runBlocking(Dispatchers.IO) { repeat(12) { tags.add("🍎", "Extra $it") } }
        tap("Settings")
        scrollTap("Manage tags")
        await("Add group")
        tap("Other")
        rule.onNode(hasText("Add group") and hasClickAction()).assertIsDisplayed()
    }

    @Test fun handednessChoiceIsSaved() {
        tap("Settings")
        scrollTap("Left-handed")
        val settings = container.settings
        rule.waitUntil(10_000) { runBlocking(Dispatchers.IO) { settings.settings.first().handedness == Handedness.LEFT } }
    }
}
