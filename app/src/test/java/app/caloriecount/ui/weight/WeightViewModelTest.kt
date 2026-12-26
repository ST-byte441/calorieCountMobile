package app.caloriecount.ui.weight

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.WeightLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import app.caloriecount.domain.LocalClock
import app.caloriecount.domain.Today
import kotlinx.coroutines.async
import java.time.LocalDate
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class WeightViewModelTest {
    private lateinit var db: AppDatabase
    private val dec11 = LocalDate.of(2026, 12, 11)
    private val dec12 = LocalDate.of(2026, 12, 12)
    private val dec15 = LocalDate.of(2026, 12, 15)
    private val dec16 = LocalDate.of(2026, 12, 16)

    private var todayDate = dec15
    private var nowTime = LocalDateTime.of(2026, 12, 15, 6, 58)
    private val created = mutableListOf<WeightViewModel>()
    private fun vm() = WeightViewModel(WeightRepository(db), Today { todayDate }, LocalClock { nowTime }).also { created += it }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun tearDown() {
        created.forEach { it.viewModelScope.cancel() }
        Thread.sleep(50)
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun WeightViewModel.await(p: (WeightUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(10_000) { state.first(p) } }

    @Test fun parsesInput() {
        assertEquals(182.0, parseWeightInput("182")!!, 0.0)
        assertEquals(182.4, parseWeightInput(" 182.4 ")!!, 0.0)
        assertEquals(182.4, parseWeightInput("182,4")!!, 0.0)
        for (bad in listOf("", "abc", "0", "1200")) assertNull(bad, parseWeightInput(bad))
    }

    @Test fun addNowStoresClockTime() = runTest {
        val vm = vm()
        assertTrue(vm.addNow("182"))
        val log = vm.await { it.logs.size == 1 }.logs.single()
        assertEquals(dec15, log.date)
        assertEquals(418, log.minuteOfDay)
    }

    @Test fun addUntimedOnPastDate() = runTest {
        val vm = vm()
        vm.selectDate(dec12)
        assertTrue(vm.addUntimed("180", dec12))
        val log = vm.await { it.date == dec12 && it.logs.size == 1 }.logs.single()
        assertEquals(dec12, log.date)
        assertNull(log.minuteOfDay)
    }

    @Test fun cannotGoPastToday() = runTest {
        val vm = vm()
        vm.nextDay()
        assertEquals(dec15, vm.state.value.date)
        vm.selectDate(dec15.plusDays(1))
        assertEquals(dec15, vm.state.value.date)
        assertFalse(vm.state.value.canGoForward)
        assertTrue(vm.state.value.isToday)
        vm.previousDay()
        val s = vm.await { it.date == dec15.minusDays(1) }
        assertTrue(s.canGoForward)
        assertFalse(s.isToday)
    }

    @Test fun shownIsLastOfDay() = runTest {
        val vm = vm()
        vm.addUntimed("181", dec15)
        nowTime = LocalDateTime.of(2026, 12, 15, 9, 0)
        vm.addNow("180")
        nowTime = LocalDateTime.of(2026, 12, 15, 7, 0)
        vm.addNow("182")
        val s = vm.await { it.logs.size == 3 }
        assertEquals(listOf(null, 420, 540), s.logs.map { it.minuteOfDay })
        assertEquals(180.0, s.shown!!.weightLb, 0.0)
    }

    @Test fun editKeepsTimeAndDate() = runTest {
        val vm = vm()
        vm.addNow("182")
        val log = vm.await { it.logs.size == 1 }.logs.single()
        assertTrue(vm.editWeight(log, "180.5"))
        val after = vm.await { it.logs.singleOrNull()?.weightLb == 180.5 }.logs.single()
        assertEquals(log.id, after.id)
        assertEquals(log.date, after.date)
        assertEquals(log.minuteOfDay, after.minuteOfDay)
    }

    @Test fun invalidInputSavesNothing() = runTest {
        val vm = vm()
        assertFalse(vm.addNow("49"))
        assertFalse(vm.addUntimed("abc", dec15))
        vm.addNow("182")
        val log = vm.await { it.logs.size == 1 }.logs.single()
        assertFalse(vm.editWeight(log, "1001"))
        assertEquals(listOf(log), db.weightDao().all())
    }

    @Test fun savedEmittedWithId() = runTest {
        val vm = vm()
        val got = async(UnconfinedTestDispatcher(testScheduler)) { vm.saved.first() }
        vm.addNow("182.44")
        val log = vm.await { it.logs.size == 1 }.logs.single()
        val saved = withContext(Dispatchers.Default) { withTimeout(10_000) { got.await() } }
        assertEquals(Saved(log.id, 182.4), saved)
    }

    @Test fun addUntimedFutureDateSavesNothing() = runTest {
        val vm = vm()
        assertFalse(vm.addUntimed("180", dec16))
        assertTrue(db.weightDao().all().isEmpty())
    }

    @Test fun saveAfterMidnightGoesOnNewDay() = runTest {
        val vm = vm()
        todayDate = dec16
        nowTime = LocalDateTime.of(2026, 12, 16, 0, 1)
        assertTrue(vm.addNow("182"))
        val s = vm.await { it.date == dec16 && it.logs.size == 1 }
        assertEquals(dec16, s.logs.single().date)
        assertEquals(1, s.logs.single().minuteOfDay)
    }

    @Test fun undoAfterChangingDateRestoresOnOriginalDay() = runTest {
        val vm = vm()
        vm.selectDate(dec12)
        vm.addUntimed("181.5", dec12)
        val log = vm.await { it.date == dec12 && it.logs.size == 1 }.logs.single()
        vm.delete(log)
        vm.await { it.logs.isEmpty() }
        vm.selectDate(dec15)
        vm.undoDelete()
        vm.selectDate(dec12)
        vm.await { it.date == dec12 && it.logs.size == 1 }
        assertEquals(listOf(log), db.weightDao().all())
    }

    @Test fun resumeOnNewDayMovesSelectionToNewToday() = runTest {
        val vm = vm()
        vm.await { it.date == dec15 && it.isToday }
        todayDate = dec16
        nowTime = LocalDateTime.of(2026, 12, 16, 7, 5)
        vm.onResume()
        val s = vm.await { it.date == dec16 }
        assertTrue(s.isToday)
        assertFalse(s.canGoForward)
        assertEquals(dec16, s.today)
        assertTrue(vm.addNow("182.4"))
        val log = vm.await { it.date == dec16 && it.logs.size == 1 }.logs.single()
        assertEquals(dec16, log.date)
        assertEquals(425, log.minuteOfDay)
    }

    @Test fun resumeOnNewDayKeepsPastSelectionAndAllowsForward() = runTest {
        val vm = vm()
        vm.selectDate(dec12)
        vm.await { it.date == dec12 }
        todayDate = dec16
        vm.onResume()
        val s = vm.await { it.today == dec16 }
        assertEquals(dec12, s.date)
        assertTrue(s.canGoForward)
        vm.selectDate(dec16)
        assertTrue(vm.await { it.date == dec16 }.isToday)
    }

    @Test fun resumeOnSameDayChangesNothing() = runTest {
        val vm = vm()
        vm.selectDate(dec12)
        vm.await { it.date == dec12 }
        vm.onResume()
        assertEquals(dec12, vm.state.value.date)
    }

    @Test fun editOfDeletedRowReportsFailure() = runTest {
        val vm = vm()
        vm.addNow("182")
        val log = vm.await { it.logs.size == 1 }.logs.single()
        db.weightDao().deleteById(log.id)
        vm.await { it.logs.isEmpty() }
        val failed = async(UnconfinedTestDispatcher(testScheduler)) { vm.editFailed.first() }
        assertTrue(vm.editWeight(log, "180"))
        withContext(Dispatchers.Default) { withTimeout(10_000) { failed.await() } }
        assertTrue(db.weightDao().all().isEmpty())
    }

    @Test fun undoRightAfterDeleteKeepsTheWeighIn() = runTest {
        val vm = vm()
        vm.addUntimed("181.5", dec15)
        val log = vm.await { it.logs.size == 1 }.logs.single()
        repeat(20) {
            vm.delete(log)
            vm.undoDelete()
            withContext(Dispatchers.Default) {
                withTimeout(10_000) { while (db.weightDao().all() != listOf(log)) Thread.sleep(5) }
                Thread.sleep(30)
            }
            assertEquals(listOf(log), db.weightDao().all())
        }
    }

    @Test fun showTodayLeavesAPastDay() = runTest {
        val vm = vm()
        vm.selectDate(dec12)
        vm.await { it.date == dec12 }
        vm.showToday()
        val s = vm.await { it.date == dec15 }
        assertTrue(s.isToday)
        assertFalse(s.canGoForward)
    }

    @Test fun showTodayAfterMidnight() = runTest {
        val vm = vm()
        vm.selectDate(dec12)
        vm.await { it.date == dec12 }
        todayDate = dec16
        vm.showToday()
        val s = vm.await { it.date == dec16 }
        assertEquals(dec16, s.today)
        assertTrue(s.isToday)
    }
}
