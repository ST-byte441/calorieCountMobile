package app.caloriecount.ui

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.inspector.WindowInspector
import androidx.activity.ComponentDialog
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.caloriecount.AppContainer
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.llm.CalorieEstimator
import app.caloriecount.llm.EstimateResult
import app.caloriecount.llm.EstimatedItem
import app.caloriecount.settings.ApiKeyStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.time.LocalDate

/** Tapping outside a pop-up on Today keeps it open when there's typing in it to lose. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class OutsideTapTest {
    private object Keys : ApiKeyStore {
        override fun get() = "set"
        override fun set(key: String) = Unit
        override fun clear() = Unit
    }

    /** Answers once the test completes [reply]. */
    private class HeldEstimator : CalorieEstimator {
        val reply = CompletableDeferred<EstimateResult>()
        override suspend fun estimate(description: String, tags: List<String>) = reply.await()
        override suspend fun reestimate(current: List<EstimatedItem>, correction: String, tags: List<String>) = reply.await()
    }

    private val estimator = HeldEstimator()
    private val fakes = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<CalorieApp>()
            app.container = AppContainer(app, apiKeysOverride = Keys, estimatorOverride = estimator)
        }
    }
    private val rule = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(fakes).around(rule)

    private val container get() = (rule.activity.application as CalorieApp).container

    private fun seed(folder: String? = null) {
        val c = container
        runBlocking(Dispatchers.IO) {
            val rows = c.days.addEntries(LocalDate.now(), listOf(NewEntry("Coffee", 5), NewEntry("Ribeye", 850)), EntrySource.MANUAL)
            if (folder != null) c.folders.create(folder, listOf(rows.last().id))
        }
        await("Coffee")
        folder?.let(::await)
    }

    private fun stored(): Set<String> {
        val c = container
        return runBlocking(Dispatchers.IO) { c.days.observeDay(LocalDate.now()).first().entries.map { it.name }.toSet() }
    }

    private fun await(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)
    private fun awaitGone(text: String) = rule.waitUntilDoesNotExist(hasText(text), 10_000)
    private fun tap(text: String) =
        rule.onNode(hasText(text) and hasClickAction()).performTouchInput { click(Offset(centerX, minOf(centerY, 40f))) }
    private fun field(label: String) = rule.onNode(hasText(label) and hasSetTextAction())
    private fun assertTyped(text: String) {
        rule.onNode(SemanticsMatcher("typed \"$text\"") { it.config.getOrNull(SemanticsProperties.EditableText)?.text == text })
            .assertIsDisplayed()
    }

    /** Touches the top window at a point given by [at], as a finger would, and lets any closing finish. */
    private fun touchTopWindow(at: (View) -> Offset) {
        settle()
        rule.runOnUiThread {
            val window = WindowInspector.getGlobalWindowViews().last()
            val (x, y) = at(window)
            val start = SystemClock.uptimeMillis()
            listOf(MotionEvent.ACTION_DOWN to 0L, MotionEvent.ACTION_UP to 50L).forEach { (action, after) ->
                MotionEvent.obtain(start, start + after, action, x, y, 0).let { window.dispatchTouchEvent(it); it.recycle() }
            }
        }
        settle()
    }

    /** Above a sheet, whose window fills the screen. A dialog's window is only as big as the dialog, so there it's above the window. */
    private fun tapOutside() = touchTopWindow {
        val fillsScreen = it.height >= rule.activity.window.decorView.height
        Offset(it.width / 2f, if (fillsScreen) 4f else -100f)
    }

    private fun settle() {
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    private fun back() {
        rule.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun openAddFood() {
        rule.onNode(hasText("+ Add food") and hasClickAction()).performClick()
        await("Enter calories")
    }

    private fun openMoveToFolder() {
        tap("Coffee")
        tap("Move to folder")
        await("New folder")
    }

    @Test fun addFoodStays() {
        openAddFood()
        tap("Enter calories")
        field("What did you eat?").performTextInput("Mash")
        field("Calories").performTextInput("240")
        tapOutside()
        assertTyped("Mash")
        assertTyped("240")
        back()
        awaitGone("What did you eat?")
    }

    @Test fun reestimateStays() {
        seed(folder = "Dinner")
        rule.onNodeWithContentDescription("Options for Dinner").performClick()
        tap("Re-estimate…")
        await("Re-estimate Dinner")
        field("What should change?").performTextInput("it was 6 oz")
        tapOutside()
        assertTyped("it was 6 oz")
        back()
        awaitGone("Re-estimate Dinner")
    }

    @Test fun editEntryStays() {
        seed()
        tap("Coffee")
        field("Name").performTextReplacement("Latte")
        tapOutside()
        assertTyped("Latte")
        back()
        awaitGone("Edit entry")
        assertEquals(setOf("Coffee", "Ribeye"), stored())
    }

    @Test fun newFolderStays() {
        seed()
        openMoveToFolder()
        tap("New folder")
        field("Name").performTextInput("Snacks")
        tapOutside()
        assertTyped("Snacks")
        back()
        awaitGone("New folder")
    }

    @Test fun renameFolderStays() {
        seed(folder = "Dinner")
        rule.onNodeWithContentDescription("Options for Dinner").performClick()
        tap("Rename")
        field("Name").performTextReplacement("Supper")
        tapOutside()
        assertTyped("Supper")
        back()
        awaitGone("Rename folder")
        rule.onNodeWithText("Dinner").assertIsDisplayed()
    }

    /** These have no typing to lose. It also proves that [tapOutside] really lands outside. */
    @Test fun calendarAndMoveToFolderStillClose() {
        seed()
        rule.onNodeWithContentDescription("Open calendar", useUnmergedTree = true).performClick()
        rule.waitUntil(10_000) { runCatching { rule.onNodeWithContentDescription("Previous month").assertIsDisplayed() }.isSuccess }
        tapOutside()
        rule.onNodeWithContentDescription("Previous month").assertDoesNotExist()
        openMoveToFolder()
        tapOutside()
        rule.onNodeWithText("New folder").assertDoesNotExist()
    }

    @Test fun estimateCarriesOn() {
        openAddFood()
        field("What did you eat?").performTextInput("steak")
        tap("Estimate with AI")
        await("Estimating...")
        tapOutside()
        estimator.reply.complete(EstimateResult.Success(listOf(EstimatedItem("Ribeye, 6 oz", 480))))
        await("Ribeye, 6 oz")
    }

    @Test fun reviewStays() {
        estimator.reply.complete(EstimateResult.Success(listOf(EstimatedItem("Ribeye, 6 oz", 480))))
        openAddFood()
        field("What did you eat?").performTextInput("steak")
        tap("Estimate with AI")
        await("Ribeye, 6 oz")
        field("Name").performTextReplacement("Sirloin")
        tapOutside()
        assertTyped("Sirloin")
    }

    @Test fun tagMenuClosesAlone() {
        openAddFood()
        tap("Enter calories")
        field("What did you eat?").performTextInput("Mash")
        rule.onNode(hasText("Tag") and hasText("None")).performClick()
        rule.waitUntilExactlyOneExists(isPopup(), 10_000)
        // The menu's own window gets the tap, at a point outside it.
        touchTopWindow { Offset(-20f, -20f) }
        rule.onNode(isPopup()).assertDoesNotExist()
        assertTyped("Mash")
    }

    private val handle get() = rule.onNodeWithContentDescription("Drag handle")

    @Test fun addFoodStaysOnHandleTap() {
        openAddFood()
        field("What did you eat?").performTextInput("Mash")
        handle.performTouchInput { click() }
        settle()
        assertTyped("Mash")
    }

    @Test fun reestimateStaysOnHandleTap() {
        seed(folder = "Dinner")
        rule.onNodeWithContentDescription("Options for Dinner").performClick()
        tap("Re-estimate…")
        await("Re-estimate Dinner")
        field("What should change?").performTextInput("it was 6 oz")
        handle.performTouchInput { click() }
        settle()
        assertTyped("it was 6 oz")
    }

    /** What a screen reader uses to close the sheet. */
    @Test fun handleDismissActionStillCloses() {
        openAddFood()
        val dismiss = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss) and hasAnyDescendant(hasText("What did you eat?")).not())
            .fetchSemanticsNode().config[SemanticsActions.Dismiss]
        rule.runOnUiThread { dismiss.action!!() }
        settle()
        rule.onNodeWithText("What did you eat?").assertDoesNotExist()
    }

    @Test fun swipeDownStillCloses() {
        openAddFood()
        rule.onNodeWithContentDescription("Drag handle").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 120f)) }
            up()
        }
        settle()
        rule.onNodeWithText("What did you eat?").assertDoesNotExist()
    }
}
