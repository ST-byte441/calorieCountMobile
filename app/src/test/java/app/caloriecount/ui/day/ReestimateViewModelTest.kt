package app.caloriecount.ui.day

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.DayRepository
import app.caloriecount.data.FolderRepository
import app.caloriecount.data.NewEntry
import app.caloriecount.data.TagRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.domain.Serving
import app.caloriecount.domain.Today
import app.caloriecount.llm.CalorieEstimator
import app.caloriecount.llm.EstimateError
import app.caloriecount.llm.EstimateResult
import app.caloriecount.llm.EstimatedItem
import app.caloriecount.llm.errorCopy
import app.caloriecount.ui.addfood.ReviewItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

private class FakeReestimator(var result: EstimateResult) : CalorieEstimator {
    var lastCurrent: List<EstimatedItem>? = null
    var lastCorrection: String? = null
    var lastTags: List<String>? = null
    override suspend fun estimate(description: String, tags: List<String>) = result
    override suspend fun reestimate(current: List<EstimatedItem>, correction: String, tags: List<String>): EstimateResult {
        lastCurrent = current; lastCorrection = correction; lastTags = tags
        return result
    }
}

/** Never answers until cancelled, and records that it was. */
private class HangingReestimator : CalorieEstimator {
    @Volatile var started = false
    @Volatile var cancelled = false
    override suspend fun estimate(description: String, tags: List<String>): EstimateResult = awaitCancellation()
    override suspend fun reestimate(current: List<EstimatedItem>, correction: String, tags: List<String>): EstimateResult {
        started = true
        try { awaitCancellation() } finally { cancelled = true }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ReestimateViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var days: DayRepository
    private lateinit var main: TestDispatcher
    private val date = LocalDate.of(2026, 12, 12)
    private val created = mutableListOf<ReestimateViewModel>()

    @Before fun setUp() {
        main = StandardTestDispatcher()
        Dispatchers.setMain(main)
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        days = DayRepository(db, Today { date })
    }

    @After fun tearDown() {
        created.forEach { it.viewModelScope.cancel() }
        main.scheduler.advanceUntilIdle()
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun dinner(): FoodFolder {
        val rows = days.addEntries(date, listOf(NewEntry("Ribeye", 850), NewEntry("Salad", Serving(100, 1.0, 2.0))), EntrySource.MANUAL)
        return FolderRepository(db).create("Dinner", rows.map { it.id })!!.first
    }

    private fun vm(folderId: Long, est: CalorieEstimator) =
        ReestimateViewModel(folderId, days, TagRepository(db), est).also { created += it }

    private fun TestScope.settle(v: ReestimateViewModel, p: (ReestimateUiState) -> Boolean): ReestimateUiState {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            if (p(v.state.value)) return v.state.value
            Thread.sleep(10)
        }
        fail("condition not reached, state=${v.state.value}")
        throw AssertionError()
    }

    @Test fun errorKeepsCorrection() = runTest {
        val folder = dinner()
        val est = FakeReestimator(EstimateResult.Failure(EstimateError.RATE_LIMITED))
        val v = vm(folder.id, est)
        val loaded = settle(v) { it.current.size == 2 }
        assertEquals("Dinner", loaded.folderName)
        v.onCorrectionChange("the salad had dressing")
        v.estimate()
        val s = settle(v) { it.error != null }
        assertEquals(ReestimateMode.Input, s.mode)
        assertEquals("the salad had dressing", s.correction)
        assertEquals(errorCopy(EstimateError.RATE_LIMITED), s.error)
        assertEquals("the salad had dressing", est.lastCorrection)
        assertEquals(listOf(EstimatedItem("Ribeye", 850), EstimatedItem("Salad", Serving(100, 1.0, 2.0))), est.lastCurrent)
        assertEquals(2, days.observeDay(date).first().entries.size)
    }

    @Test fun emptyReviewCannotSave() = runTest {
        val folder = dinner()
        val v = vm(folder.id, FakeReestimator(EstimateResult.Success(listOf(EstimatedItem("Ribeye", 700)))))
        settle(v) { it.current.size == 2 }
        v.estimate() // an empty correction asks for a fresh look
        val s = settle(v) { it.mode is ReestimateMode.Review }
        assertEquals(listOf(ReviewItem("Ribeye", "700")), (s.mode as ReestimateMode.Review).items)
        assertTrue(s.canSave)
        v.removeItem(0)
        assertFalse(v.state.value.canSave)
        v.save()
        advanceUntilIdle()
        assertTrue(v.state.value.mode is ReestimateMode.Review)
        assertEquals(setOf("Ribeye", "Salad"), days.observeDay(date).first().entries.map { it.name }.toSet())
    }

    @Test fun saveEmitsReplaced() = runTest {
        val folder = dinner()
        val v = vm(folder.id, FakeReestimator(EstimateResult.Success(listOf(EstimatedItem("Ribeye", 700), EstimatedItem("Caesar salad", 350)))))
        settle(v) { it.current.size == 2 }
        v.onCorrectionChange("smaller steak")
        v.estimate()
        settle(v) { it.mode is ReestimateMode.Review }
        v.editItem(1, ReviewItem("Caesar salad", "300"))
        v.save()
        val s = settle(v) { it.mode is ReestimateMode.Saved }
        val r = (s.mode as ReestimateMode.Saved).replaced
        assertEquals(folder.id, r.folder.id)
        assertEquals(setOf("Ribeye", "Salad"), r.removed.map { it.name }.toSet())
        assertEquals(listOf("Ribeye" to 700, "Caesar salad" to 300), r.added.map { it.name to it.calories })
        assertEquals(listOf(700, 300), db.foodDao().inFolder(folder.id).sortedBy { it.position }.map { it.calories })
    }
    @Test fun saveOnGoneFolderReportsIt() = runTest {
        val folder = dinner()
        val v = vm(folder.id, FakeReestimator(EstimateResult.Success(listOf(EstimatedItem("Ribeye", 700)))))
        settle(v) { it.current.size == 2 }
        v.estimate()
        settle(v) { it.mode is ReestimateMode.Review }
        FolderRepository(db).ungroup(folder.id)
        v.save()
        val s = settle(v) { it.error != null }
        assertEquals(FOLDER_GONE, s.error)
        assertTrue(s.mode is ReestimateMode.Review)
        assertEquals(setOf("Ribeye", "Salad"), days.observeDay(date).first().entries.map { it.name }.toSet())
    }
    @Test fun closingDuringEstimateCancelsTheRequest() = runTest {
        val folder = dinner()
        val est = HangingReestimator()
        val v = vm(folder.id, est)
        settle(v) { it.current.size == 2 }
        v.onCorrectionChange("less dressing")
        v.estimate()
        settle(v) { it.mode == ReestimateMode.Estimating && est.started }
        v.reset() // what the sheet does when it leaves
        val s = settle(v) { it.current.size == 2 }
        assertTrue(est.cancelled)
        assertEquals(ReestimateMode.Input, s.mode)
        assertEquals("", s.correction)
        assertEquals(setOf("Ribeye", "Salad"), days.observeDay(date).first().entries.map { it.name }.toSet())
    }

    @Test fun saveStartedBeforeCloseStillCommits() = runTest {
        val folder = dinner()
        val v = vm(folder.id, FakeReestimator(EstimateResult.Success(listOf(EstimatedItem("Steak dinner", 1100)))))
        settle(v) { it.current.size == 2 }
        v.estimate()
        settle(v) { it.mode is ReestimateMode.Review }
        v.save()
        v.reset()
        val deadline = System.currentTimeMillis() + 10_000
        while (db.foodDao().inFolder(folder.id).map { it.name } != listOf("Steak dinner") && System.currentTimeMillis() < deadline) {
            advanceUntilIdle(); Thread.sleep(10)
        }
        assertEquals(listOf("Steak dinner"), db.foodDao().inFolder(folder.id).map { it.name })
        val s = settle(v) { it.current.map { e -> e.name } == listOf("Steak dinner") }
        assertEquals(ReestimateMode.Input, s.mode) // the next opening starts clean, not Saved
    }
}
