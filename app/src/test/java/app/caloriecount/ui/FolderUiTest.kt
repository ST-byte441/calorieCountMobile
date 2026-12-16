package app.caloriecount.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import app.caloriecount.AppContainer
import app.caloriecount.llm.CalorieEstimator
import app.caloriecount.llm.EstimateResult
import app.caloriecount.llm.EstimatedItem
import app.caloriecount.settings.ApiKeyStore
import androidx.compose.ui.test.assertIsEnabled
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

private class FakeKeys(var key: String? = null) : ApiKeyStore {
    override fun get() = key
    override fun set(key: String) { this.key = key }
    override fun clear() { key = null }
}

private class FakeEstimator : CalorieEstimator {
    var reply: EstimateResult = EstimateResult.Success(emptyList())
    var lastCorrection: String? = null
    override suspend fun estimate(description: String, tags: List<String>) = reply
    override suspend fun reestimate(current: List<EstimatedItem>, correction: String, tags: List<String>): EstimateResult {
        lastCorrection = correction
        return reply
    }
}

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class FolderUiTest {
    private val keys = FakeKeys()
    private val estimator = FakeEstimator()

    /** Runs before the activity starts, so the screen uses the fake key and estimator. */
    private val fakes = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<CalorieApp>()
            app.container = AppContainer(app, apiKeysOverride = keys, estimatorOverride = estimator)
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(fakes).around(compose)
    private val rule get() = compose

    /** Logs [foods] today, with those in [inside] in a closed folder. */
    private fun seed(vararg foods: Pair<String, Int>, folder: String? = null, inside: List<String> = emptyList()) {
        val container = (rule.activity.application as CalorieApp).container // not from the IO thread below
        runBlocking(Dispatchers.IO) {
            val rows = container.days.addEntries(LocalDate.now(), foods.map { NewEntry(it.first, it.second) }, EntrySource.MANUAL)
            if (folder != null) container.folders.create(folder, rows.filter { it.name in inside }.map { it.id })
        }
        await(folder ?: foods.first().first)
    }

    private fun await(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)
    private fun awaitGone(text: String) = rule.waitUntilDoesNotExist(hasText(text), 10_000)
    /** Presses on the first line, so a food row opens rather than its amount buttons being hit (they sit mid-row when the handle is on the left). */
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performTouchInput { click(Offset(centerX, minOf(centerY, 40f))) }
    private fun tapIcon(description: String) = rule.onNodeWithContentDescription(description).performClick()
    private fun field(label: String) = rule.onNode(hasText(label) and hasSetTextAction())

    private fun dinner() = seed("Ribeye" to 850, "Salad" to 200, "Coffee" to 5, folder = "Dinner", inside = listOf("Ribeye", "Salad"))

    @Test fun closedFolderShowsTotalAndHidesFoods() {
        dinner()
        await("1,050 Cal")
        await("1,055 Cal") // the day
        rule.onNodeWithText("Ribeye").assertDoesNotExist()
        tap("Dinner")
        await("Ribeye")
        rule.onNodeWithText("Salad").assertIsDisplayed()
        tap("Dinner")
        awaitGone("Ribeye")
    }

    @Test fun renameAndUngroup() {
        dinner()
        tapIcon("Options for Dinner")
        tap("Rename")
        field("Name").performTextReplacement("Dinner out")
        tap("Save")
        await("Dinner out")
        tapIcon("Options for Dinner out")
        tap("Ungroup")
        awaitGone("Dinner out")
        await("Ribeye")
        await("Folder ungrouped")
        tap("Undo")
        await("Dinner out")
        awaitGone("Ribeye")
    }

    @Test fun addFoodInsideFolder() {
        dinner()
        tap("Dinner")
        await("Ribeye")
        tapIcon("Add food to Dinner")
        tap("Enter calories")
        field("What did you eat?").performTextInput("Mash")
        field("Calories").performTextInput("380")
        tap("Save")
        await("1,430 Cal")
        await("1,435 Cal")
        tap("Dinner")
        awaitGone("Mash")
    }

    @Test fun plusWorksInsideFolder() {
        dinner()
        tap("Dinner")
        await("Salad")
        tapIcon("One more Salad")
        await("400 Cal")
        await("1,250 Cal")
        await("1,255 Cal")
    }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun folderRowFitsNarrowLargeText() {
        val name = "Anniversary dinner at the steakhouse with the whole family 26"
        seed("Ribeye" to 12850, folder = name, inside = listOf("Ribeye"))
        rule.onNode(hasText("12,850 Cal") and hasText(name)).assertIsDisplayed()
        rule.onNodeWithContentDescription("Options for $name").assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test fun moveToFolderFromEditDialog() {
        seed("Ribeye" to 850, "Coffee" to 5)
        tap("Ribeye")
        tap("Move to folder")
        rule.onNodeWithText("No folder").assertDoesNotExist()
        tap("New folder")
        field("Name").performTextInput("Dinner")
        tap("Create")
        await("Dinner")
        await("Folder created")
        rule.onNode(hasText("Dinner") and hasText("850 Cal")).assertIsDisplayed()
        tap("Dinner")
        awaitGone("Ribeye")
        rule.onNodeWithText("Coffee").assertIsDisplayed()
    }

    @Test fun moveToExistingFolderAndOut() {
        dinner()
        tap("Coffee")
        tap("Move to folder")
        rule.onNode(hasText("Dinner") and isSelectable()).assertIsNotSelected().performClick()
        await("Moved to Dinner")
        awaitGone("Coffee")
        tap("Dinner")
        await("Coffee")
        tap("Coffee")
        tap("Move to folder")
        rule.onNode(hasText("Dinner") and isSelectable()).assertIsSelected()
        tap("No folder")
        await("Removed from Dinner")
        tap("Dinner")
        awaitGone("Ribeye")
        rule.onNodeWithText("Coffee").assertIsDisplayed()
    }

    @Test fun moveButtonKeepsTypedEdits() {
        dinner()
        tap("Coffee")
        field("Calories").performTextReplacement("")
        rule.onNodeWithText("Move to folder").assertIsNotEnabled()
        field("Calories").performTextReplacement("120")
        field("Name").performTextReplacement("Latte")
        tap("Move to folder")
        tap("Cancel")
        rule.waitUntilExactlyOneExists(hasText("Latte") and hasText("120 Cal"), 10_000)
    }

    @Test fun rowOffersMoveAsAccessibilityAction() {
        dinner()
        val action = rule.onNodeWithText("Coffee").fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .single { it.label == "Move to folder" }
        rule.runOnUiThread { action.action() }
        rule.onNodeWithText("New folder").assertIsDisplayed()
    }

    @Test fun cancelNamingMovesNothing() {
        seed("Ribeye" to 850)
        tap("Ribeye")
        tap("Move to folder")
        tap("New folder")
        tap("Cancel")
        rule.onNodeWithText("Ribeye").assertIsDisplayed()
        rule.onNodeWithText("Folder created").assertDoesNotExist()
    }

    @Test fun sortMenuSortsByCalories() {
        seed("Coffee" to 5, "Ribeye" to 850, "Salad" to 200)
        await("Ribeye")
        tap("Sort")
        tap("Calories")
        await("Sorted by calories")
        val y = { t: String -> rule.onNodeWithText(t).fetchSemanticsNode().positionInRoot.y }
        assert(y("Ribeye") < y("Salad") && y("Salad") < y("Coffee"))
    }

    @Test fun sortButtonHiddenWhenEmpty() {
        await("Nothing logged yet")
        rule.onAllNodes(hasText("Sort")).assertCountEquals(0)
    }
    @Test fun reestimateDisabledWithoutKey() {
        dinner()
        tapIcon("Options for Dinner")
        await("Add an API key in Settings")
        rule.onNode(hasText("Re-estimate…") and hasClickAction()).assertIsNotEnabled()
    }

    @Test fun reestimateFlowReplacesFoodsAndUndo() {
        dinner()
        keys.key = "set"
        // The key is checked again when the screen comes back.
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        estimator.reply = EstimateResult.Success(listOf(EstimatedItem("Ribeye, 6 oz", 480), EstimatedItem("Salad", 200)))
        tapIcon("Options for Dinner")
        rule.onNodeWithText("Add an API key in Settings").assertDoesNotExist()
        tap("Re-estimate…")
        await("Re-estimate Dinner")
        await("Ribeye") // the current foods, read-only
        field("What should change?").performTextInput("the steak was 6 oz")
        tap("Send")
        await("Ribeye, 6 oz")
        rule.onNode(hasText("Save") and hasClickAction()).assertIsEnabled()
        tap("Save")
        await("Folder re-estimated")
        assert(estimator.lastCorrection == "the steak was 6 oz")
        await("680 Cal") // the folder
        await("685 Cal") // the day
        tap("Undo")
        await("1,050 Cal")
        await("1,055 Cal")
        tap("Dinner")
        await("Ribeye")
        rule.onNodeWithText("Ribeye, 6 oz").assertDoesNotExist()
    }
}
