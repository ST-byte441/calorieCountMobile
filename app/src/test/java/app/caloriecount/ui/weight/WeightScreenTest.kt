package app.caloriecount.ui.weight

import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.caloriecount.MainActivity
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.LocalClock
import app.caloriecount.domain.Today
import app.caloriecount.domain.TimeOfDay
import app.caloriecount.ui.theme.PastelSkies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class WeightScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val dec14 = LocalDate.of(2026, 12, 14)
    private val dec15 = LocalDate.of(2026, 12, 15)
    private val dec16 = LocalDate.of(2026, 12, 16)
    private var todayDate = dec15
    private var now = LocalDateTime.of(2026, 12, 15, 6, 58)

    private lateinit var db: AppDatabase
    private lateinit var vm: WeightViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        vm = WeightViewModel(WeightRepository(db), Today { todayDate }, LocalClock { now })
    }

    @After fun tearDown() {
        vm.viewModelScope.cancel()
        Thread.sleep(50)
        db.close()
    }

    private fun show() {
        rule.runOnUiThread { rule.activity.setContent { MaterialTheme { WeightScreen(vm) } } }
        rule.waitForIdle()
    }

    private fun seed(date: LocalDate, minute: Int?, lb: Double): WeightLog =
        runBlocking(Dispatchers.IO) { WeightRepository(db).add(date, minute, lb) }

    private fun logs(): List<WeightLog> = runBlocking(Dispatchers.IO) { db.weightDao().all() }

    private fun await(m: SemanticsMatcher) = rule.waitUntilAtLeastOneExists(m, 10_000)
    private fun awaitGone(m: SemanticsMatcher) = rule.waitUntilDoesNotExist(m, 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
    private fun row(weight: String) = rule.onNode(hasText(weight) and hasClickAction())
    private fun field() = rule.onNode(hasSetTextAction())
    private fun scale(description: String) = hasContentDescription(description)
    private fun tapScale() = rule.onNode(hasContentDescription("Scale, ", substring = true)).performClick()

    @Test fun tapScaleLogsForToday() {
        show()
        tapScale()
        await(hasText("New weigh-in"))
        await(hasText("Today · 6:58 am"))
        field().performTextInput("182.4")
        tap("Save weight")
        await(hasContentDescription("Saved 182.4 lb"))
        awaitGone(hasText("New weigh-in"))
        rule.waitUntilExactlyOneExists(hasText("6:58 am"), 10_000)
        await(scale("Scale, 182.4 lb. Tap to log"))
        val log = logs().single()
        assertEquals(dec15, log.date)
        assertEquals(418, log.minuteOfDay)
    }

    @Test fun backfillShowsNoTime() {
        show()
        rule.onNodeWithContentDescription("Previous day").performClick()
        await(hasText("Mon, Dec 14"))
        tapScale()
        await(hasText("Mon, Dec 14 · No time"))
        field().performTextInput("180")
        tap("Save weight")
        awaitGone(hasText("New weigh-in"))
        await(hasText("—"))
        val log = logs().single()
        assertEquals(dec14, log.date)
        assertNull(log.minuteOfDay)
    }

    @Test fun editKeepsTime() {
        val seeded = seed(dec15, 418, 182.8)
        show()
        await(hasText("182.8 lb") and hasClickAction())
        row("182.8 lb").performClick()
        await(hasText("Edit weigh-in"))
        await(hasText("Today · 6:58 am"))
        field().performTextReplacement("181")
        tap("Save changes")
        await(hasText("181.0 lb") and hasClickAction())
        assertEquals(listOf(seeded.copy(weightLb = 181.0)), logs())
    }

    @Test fun deleteFromSheetThenUndo() {
        val seeded = seed(dec15, 418, 182.8)
        show()
        await(hasText("182.8 lb") and hasClickAction())
        row("182.8 lb").performClick()
        await(hasText("Edit weigh-in"))
        tap("Delete")
        await(hasText("Deleted"))
        rule.waitUntil(10_000) { logs().isEmpty() }
        tap("Undo")
        rule.waitUntil(10_000) { logs() == listOf(seeded) }
        await(hasText("182.8 lb") and hasClickAction())
    }

    @Test fun swipeDeleteThenUndo() {
        val seeded = seed(dec15, 418, 182.8)
        show()
        await(hasText("182.8 lb") and hasClickAction())
        row("182.8 lb").performTouchInput { swipeLeft() }
        await(hasText("Deleted"))
        rule.waitUntil(10_000) { logs().isEmpty() }
        tap("Undo")
        rule.waitUntil(10_000) { logs() == listOf(seeded) }
        await(hasText("182.8 lb") and hasClickAction())
        row("182.8 lb").assertIsDisplayed()
    }

    @Test fun invalidWeightShowsError() {
        show()
        tapScale()
        await(hasText("New weigh-in"))
        field().performTextInput("20")
        tap("Save weight")
        await(hasText("Enter a weight between 50 and 1,000 lb."))
        rule.onNode(hasText("New weigh-in")).assertExists()
        assertEquals(emptyList<WeightLog>(), logs())
    }

    @Test fun doubleTapSaveLogsOnce() {
        show()
        tapScale()
        await(hasText("New weigh-in"))
        field().performTextInput("182.4")
        val save = rule.onNode(hasText("Save weight") and hasClickAction())
        // No frame between the taps, as with two quick taps before the button can redraw as disabled.
        rule.mainClock.autoAdvance = false
        save.performSemanticsAction(SemanticsActions.OnClick)
        save.performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.autoAdvance = true
        await(hasContentDescription("Saved 182.4 lb"))
        awaitGone(hasText("New weigh-in"))
        Thread.sleep(200)
        rule.waitForIdle()
        assertEquals(1, logs().size)
    }

    @Test fun deletingLastLogBlanksScale() {
        seed(dec15, 418, 182.8)
        show()
        await(scale("Scale, 182.8 lb. Tap to log"))
        row("182.8 lb").performClick()
        await(hasText("Edit weigh-in"))
        tap("Delete")
        await(scale("Scale, no weigh-in. Tap to log"))
    }

    @Test fun cannotGoForwardFromToday() {
        show()
        await(hasText("Today, Tue, Dec 15"))
        rule.onNodeWithContentDescription("Next day").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Previous day").performClick()
        await(hasText("Mon, Dec 14"))
        rule.onNodeWithContentDescription("Next day").assertIsEnabled().performClick()
        await(hasText("Today, Tue, Dec 15"))
        rule.onNodeWithContentDescription("Next day").assertIsNotEnabled()
    }

    private fun pauseAndResume() {
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
    }

    @Test fun resumeNextMorningLogsTimedOnNewDay() {
        seed(dec15, 418, 182.8)
        show()
        await(hasText("Today, Tue, Dec 15"))
        await(scale("Scale, 182.8 lb. Tap to log"))
        todayDate = dec16
        now = LocalDateTime.of(2026, 12, 16, 7, 5)
        pauseAndResume()
        await(hasText("Today, Wed, Dec 16"))
        await(scale("Scale, no weigh-in. Tap to log"))
        rule.onNodeWithContentDescription("Next day").assertIsNotEnabled()
        tapScale()
        await(hasText("Today · 7:05 am"))
        field().performTextInput("182.4")
        tap("Save weight")
        awaitGone(hasText("New weigh-in"))
        rule.waitUntil(10_000) { logs().size == 2 }
        val log = logs().single { it.date == dec16 }
        assertEquals(425, log.minuteOfDay)
        assertEquals(182.4, log.weightLb, 0.0)
    }

    @Test fun savedPillIsAnnounced() {
        show()
        // One live region stays on screen, so a change to it is announced.
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)).assertExists()
        tapScale()
        await(hasText("New weigh-in"))
        field().performTextInput("182.4")
        tap("Save weight")
        await(hasContentDescription("Saved 182.4 lb"))
        rule.onNode(hasContentDescription("Saved 182.4 lb"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Saved 182.4 lb")))
    }

    @Test fun sheetOpenPastMidnightShowsNewDay() {
        now = LocalDateTime.of(2026, 12, 15, 23, 59)
        show()
        tapScale()
        await(hasText("Today · 11:59 pm"))
        todayDate = dec16
        now = LocalDateTime.of(2026, 12, 16, 0, 1)
        rule.mainClock.advanceTimeBy(61_000)
        await(hasText("Today · 12:01 am"))
        field().performTextInput("182.4")
        tap("Save weight")
        awaitGone(hasText("New weigh-in"))
        rule.waitUntil(10_000) { logs().size == 1 }
        val log = logs().single()
        assertEquals(dec16, log.date)
        assertEquals(1, log.minuteOfDay)
    }

    @Test fun editOfDeletedRowClosesSheet() {
        val seeded = seed(dec15, 418, 182.8)
        show()
        await(hasText("182.8 lb") and hasClickAction())
        row("182.8 lb").performClick()
        await(hasText("Edit weigh-in"))
        runBlocking(Dispatchers.IO) { db.weightDao().deleteById(seeded.id) }
        field().performTextReplacement("181")
        tap("Save changes")
        awaitGone(hasText("Edit weigh-in"))
        assertEquals(emptyList<WeightLog>(), logs())
    }

    @Test fun skyFillsTheWholeTab() {
        // 6:58 am is sunrise: the corners of the tab are sky, not the plain page background.
        show()
        val px = rule.onRoot().captureToImage().toPixelMap()
        val sky = PastelSkies.getValue(TimeOfDay.SUNRISE)
        fun near(a: Color, b: Color) = abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < 0.03f
        assertTrue("top-left corner ${px[4, 4]}", near(px[4, 4], sky.top))
        // The nearest hill fades into the sky's bottom colour, all the way down.
        assertTrue("bottom-left corner ${px[4, px.height - 4]}", near(px[4, px.height - 4], sky.bottom))
    }
}
