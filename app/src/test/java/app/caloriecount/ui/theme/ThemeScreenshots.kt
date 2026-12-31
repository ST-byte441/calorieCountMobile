package app.caloriecount.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.timeOfDay
import app.caloriecount.ui.weight.Scale
import app.caloriecount.ui.weight.SkyBackdrop
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Serving
import app.caloriecount.domain.Sex
import app.caloriecount.settings.Handedness
import app.caloriecount.settings.ThemeChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Saves a picture of each screen to `app/build/screenshots/`, to look at after changing a theme. */
@OptIn(ExperimentalTestApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class ThemeScreenshots(private val choice: ThemeChoice) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as CalorieApp).container
    private val today = LocalDate.now()

    /** The settings file outlives each test, so the next one would start left-handed. */
    @After fun resetSettings() {
        val c = container
        runBlocking(Dispatchers.IO) { c.settings.setBodyDetails(null) }
        handedness(Handedness.RIGHT)
        theme(ThemeChoice.LIGHT)
    }

    @Before fun useTheme() = theme(choice)

    private fun theme(choice: ThemeChoice) {
        val c = container
        runBlocking(Dispatchers.IO) { c.settings.setTheme(choice) }
        rule.waitUntil(10_000) { c.theme.value == choice }
        rule.waitForIdle()
    }

    private fun handedness(h: Handedness) {
        val settings = container.settings
        runBlocking(Dispatchers.IO) { settings.setHandedness(h) }
    }

    private fun save(name: String, node: SemanticsNodeInteraction = rule.onRoot()) {
        rule.waitForIdle()
        write(name, node.captureToImage().asAndroidBitmap())
    }

    /** Sheets and menus open in a window of their own, which captureToImage can't see. It's found here by [text] in it. */
    private fun saveWindowWith(text: String, name: String) {
        rule.mainClock.advanceTimeBy(1_000)
        val root = rule.onNode(isRoot() and hasAnyDescendant(hasText(text))).fetchSemanticsNode().root as ViewRootForTest
        val bitmap = rule.runOnUiThread {
            val view = root.view.rootView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        write(name, bitmap)
    }

    private fun write(name: String, bitmap: Bitmap) {
        val file = File("build/screenshots/${choice.name.lowercase()}-$name.png").apply { parentFile!!.mkdirs(); delete() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("$file is empty", file.length() > 0)
    }

    private fun await(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()

    /** The mockup's three foods, with Dinner holding two of them and Snacks one more when [folders] is true. */
    private fun seed(folders: Boolean) {
        val c = container
        runBlocking(Dispatchers.IO) {
            val tags = c.tags.observeAll().first()
            val rows = c.days.addEntries(
                today,
                listOf(
                    NewEntry("Kirkland Sparkling Energy", Serving(10), tags.first { it.name == "Beverage" }.id),
                    NewEntry("Loaded Potato with bacon", Serving(160, 1.0, 2.0), tags.first { it.name == "Potatoes" }.id),
                    NewEntry("Fried egg", Serving(90, 1.0, 3.0), tags.first { it.name == "Eggs & dairy" }.id),
                ) + if (folders) listOf(NewEntry("Chips", Serving(180))) else emptyList(),
                EntrySource.MANUAL,
            )
            if (folders) {
                c.folders.create("Dinner", listOf(rows[1].id, rows[2].id))
                c.folders.create("Snacks", listOf(rows[3].id))
            }
        }
        await("Kirkland Sparkling Energy")
        if (folders) {
            await("Dinner")
            rule.waitForIdle()
            rule.onNode(hasText("Dinner") and hasClickAction()).performTouchInput { click(Offset(centerX, centerY)) }
            await("Fried egg")
        }
    }

    @Test fun todayWithFoods() { seed(folders = false); save("today") }
    @Test fun todayWithFolders() { seed(folders = true); save("today-folders") }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun todayNarrowLargeText() { seed(folders = true); save("today-narrow-large-text") }

    @Test fun leftHanded() { handedness(Handedness.LEFT); seed(folders = true); save("today-left-handed") }
    @Test fun emptyDay() { await("Nothing logged yet"); save("today-empty") }

    @Test fun overGoal() {
        val days = container.days
        runBlocking(Dispatchers.IO) { days.addEntries(today, listOf(NewEntry("Pizza", 2230)), EntrySource.MANUAL) }
        await("Pizza")
        save("today-over-goal")
    }

    @Test fun fastDay() {
        val days = container.days
        runBlocking(Dispatchers.IO) { days.markFast(today) }
        await("Undo fast")
        save("today-fast")
    }

    @Test fun editDialog() {
        seed(folders = false)
        rule.onNode(hasText("Fried egg") and hasClickAction()).performTouchInput { click(Offset(centerX, 20f)) }
        await("Edit entry")
        save("edit-dialog", rule.onNode(isDialog()))
    }

    private fun openTags() {
        tap("Settings")
        rule.onNode(hasText("Manage tags") and hasClickAction()).performScrollTo().performClick()
        await("Add group")
    }

    @Test fun manageTags() {
        openTags()
        saveWindowWith("Add group", "tags")
        tap("Sides")
        await("🍲 Soup")
        saveWindowWith("Add group", "tags-open")
    }

    @Test fun draggingATag() {
        openTags()
        tap("Sides")
        await("🍲 Soup")
        fun center(name: String) = rule.onNodeWithContentDescription("Reorder $name").fetchSemanticsNode().boundsInRoot.center
        val from = center("Soup")
        val to = center("Fries")
        val window = rule.onNode(isRoot() and hasAnyDescendant(hasText("Add group")))
        window.performTouchInput { down(from); repeat(5) { moveBy((to - from) / 5f) } }
        saveWindowWith("Add group", "tags-dragging")
        window.performTouchInput { cancel() }
    }

    @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.5f)
    @Test fun manageTagsNarrowLargeText() { openTags(); tap("Sides"); await("🍲 Soup"); saveWindowWith("Add group", "tags-narrow-large-text") }

    @Test fun tagEditor() {
        openTags()
        tap("Entrees")
        await("🍚 Rice")
        rule.onNode(hasText("Rice", substring = true) and hasClickAction()).performClick()
        await("Edit tag")
        saveWindowWith("Edit tag", "tag-editor")
    }

    @Test fun suggestedTags() {
        val tags = container.tags
        runBlocking(Dispatchers.IO) { tags.observeAll().first().filter { it.position % 3 != 0 }.forEach { tags.delete(it.id) } }
        openTags()
        tap("Add suggested tags")
        await("Cancel")
        saveWindowWith("Cancel", "tags-suggested")
    }

    @Test fun tagMenu() {
        seed(folders = false)
        rule.onNode(hasText("Fried egg") and hasClickAction()).performTouchInput { click(Offset(centerX, 20f)) }
        await("Edit entry")
        rule.onNode(hasText("Tag") and hasClickAction()).performClick()
        await("Entrees")
        saveWindowWith("Entrees", "tag-menu")
    }

    @Test fun calendar() {
        val days = container.days
        runBlocking(Dispatchers.IO) {
            days.markFast(today.minusDays(1))
            days.addEntries(today.minusDays(3), listOf(NewEntry("Salad", 400)), EntrySource.MANUAL)
            days.addEntries(today, listOf(NewEntry("Toast", 90)), EntrySource.MANUAL)
        }
        await("Toast")
        rule.onNodeWithContentDescription("Open calendar", useUnmergedTree = true).performTouchInput { click() }
        rule.waitUntilExactlyOneExists(isDialog(), 10_000)
        save("calendar", rule.onNode(isDialog()))
    }

    @Test fun trends() {
        val days = container.days
        val weights = container.weights
        runBlocking(Dispatchers.IO) {
            weights.add(today.minusDays(3), null, 184.0)
            weights.add(today.minusDays(1), null, 183.2)
            weights.add(today, null, 182.4)
            for (i in 0L..3L) days.addEntries(today.minusDays(i), listOf(NewEntry("Salad", 1400 + 300 * i.toInt())), EntrySource.MANUAL)
        }
        tap("Trends")
        await("avg/day")
        // The chart loads its data off the test's clock, then animates in.
        repeat(20) { Thread.sleep(100); rule.mainClock.advanceTimeBy(200); rule.waitForIdle() }
        save("trends")
    }

    @Test fun weight() {
        val weights = container.weights
        runBlocking(Dispatchers.IO) { weights.add(today, 424, 183.0); weights.add(today, 1032, 182.4) }
        tap("Weight")
        await("182.4 lb")
        save("weight")
    }

    /** The sky, scale and caption on their own, since the app's clock can't be set from here. */
    @Test fun skies() {
        for ((name, hour) in listOf("sunrise" to 7, "midday" to 11, "afternoon" to 14, "sunset" to 17, "night" to 22)) {
            rule.runOnUiThread {
                rule.activity.setContent {
                    CalorieTheme(choice.theme(phoneIsDark = false)) {
                        val sky = LocalAppStyle.current.weight.skies.getValue(timeOfDay(hour * 60))
                        val colors = MaterialTheme.colorScheme
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            SkyBackdrop(today.atTime(hour, 0), scale = { null }, modifier = Modifier.matchParentSize())
                            Scale(
                                WeightLog(1, today, hour * 60, 182.4), flash = false, onClick = {},
                                caption = captionColor(colors.primary, colors.onSurface, sky),
                            )
                        }
                    }
                }
            }
            rule.mainClock.advanceTimeBy(2_000)
            save("sky-$name")
        }
    }
    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun settingsNarrowLargeText() { tap("Settings"); save("settings-narrow-large-text") }

    @Test fun settings() { tap("Settings"); save("settings") }

    @Test fun suggestedGoal() {
        val c = container
        runBlocking(Dispatchers.IO) {
            c.settings.setBodyDetails(BodyDetails(66, today.minusYears(31), Sex.MALE, ActivityLevel.LIGHT, Pace.ONE))
            c.weights.add(today, 400, 169.3)
        }
        tap("Settings")
        await("Use 1,790")
        save("settings-suggested-goal")
        tap("Change details")
        await("Pace (lb a week)")
        save("goal-details")
    }

    @Test fun sortMenu() { seed(folders = false); tap("Sort"); await("Time added"); saveWindowWith("Time added", "sort-menu") }
    @Test fun addFoodSheet() { tap("+ Add food"); await("Enter calories"); saveWindowWith("Enter calories", "add-food-sheet") }

    @Test fun weighInSheet() {
        tap("Weight")
        rule.onNode(hasContentDescription("Scale, ", substring = true)).performClick()
        await("New weigh-in")
        saveWindowWith("New weigh-in", "weigh-in-sheet")
    }

    @Test fun undoMessage() {
        seed(folders = false)
        when (choice.theme(phoneIsDark = false).style.rowAction) {
            RowAction.TRASH -> rule.onNodeWithContentDescription("Delete Fried egg").performClick()
            RowAction.MENU -> { rule.onNodeWithContentDescription("Options for Fried egg").performClick(); tap("Delete") }
        }
        await("Undo")
        save("undo-message")
    }

    @Test fun draggingOverAFood() {
        seed(folders = false)
        fun center(name: String) = rule.onNodeWithContentDescription("Reorder or group $name").fetchSemanticsNode().boundsInRoot.center
        val from = center("Fried egg")
        val to = center("Loaded Potato with bacon")
        rule.onRoot().performTouchInput { down(from); repeat(5) { moveBy((to - from) / 5f) } }
        save("today-dragging")
        rule.onRoot().performTouchInput { cancel() }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ThemeChoice.entries.filter { it != ThemeChoice.MATCH_PHONE }
    }
}
