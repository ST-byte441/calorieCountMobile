package app.caloriecount.ui.trends

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.DayRepository
import app.caloriecount.data.NewEntry
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.domain.Today
import app.caloriecount.domain.TrendRange
import app.caloriecount.domain.periodContaining
import app.caloriecount.settings.SettingsStore
import java.io.File
import java.time.LocalDate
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TrendsViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var file: File
    private var date = LocalDate.of(2026, 12, 12)
    private val today = Today { date }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        file = File.createTempFile("trends", ".preferences_pb").also { it.delete() }
    }

    @After fun tearDown() {
        created.forEach { it.viewModelScope.cancel() }
        Thread.sleep(50)
        db.close()
        file.delete()
        Dispatchers.resetMain()
    }

    private val created = mutableListOf<TrendsViewModel>()

    private fun vm() = TrendsViewModel(
        DayRepository(db, today), WeightRepository(db),
        SettingsStore(PreferenceDataStoreFactory.create { file }), today,
    ).also { created += it }

    private suspend fun TrendsViewModel.await(p: (TrendsUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(10_000) { state.first(p) } }

    @Test fun navigation() = runTest {
        val vm = vm()
        val s0 = vm.await { it.tiles.isNotEmpty() }
        assertFalse(s0.canGoForward)
        assertEquals("Dec 7 – Dec 13", s0.label)
        assertEquals(7, s0.bars.size)

        vm.next() // no-op on current period
        assertEquals("Dec 7 – Dec 13", vm.await { it.tiles.isNotEmpty() }.label)

        vm.previous()
        val prev = vm.await { it.label == "Nov 30 – Dec 6" && it.tiles.isNotEmpty() }
        assertTrue(prev.canGoForward)

        vm.next()
        assertFalse(vm.await { it.label == "Dec 7 – Dec 13" && it.tiles.isNotEmpty() }.canGoForward)

        vm.setRange(TrendRange.MONTH)
        val m = vm.await { it.range == TrendRange.MONTH && it.tiles.isNotEmpty() }
        assertEquals("December 2026", m.label)
        assertFalse(m.canGoForward)
    }

    @Test fun chartHasOnePointPerDay() = runTest {
        val repo = WeightRepository(db)
        repo.add(LocalDate.of(2026, 12, 8), 20 * 60, 183.0)
        repo.add(LocalDate.of(2026, 12, 8), 6 * 60, 180.0)
        repo.add(LocalDate.of(2026, 12, 10), null, 181.0)
        val s = vm().await { it.weights.size == 2 }
        assertEquals(listOf(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 10)), s.weights.map { it.date })
        assertEquals(180.0, s.weights[0].weightLb, 0.0001)
    }

    @Test fun threeMonthsIsCalendarMonths() = runTest {
        val vm = vm()
        vm.setRange(TrendRange.THREE_MONTHS)
        val s = vm.await { it.range == TrendRange.THREE_MONTHS && it.tiles.isNotEmpty() }
        assertEquals("Oct – Dec 2026", s.label)
        assertEquals(92, s.bars.size)
        assertEquals(LocalDate.of(2026, 10, 1), s.bars.first().date)
        vm.previous()
        assertEquals(92, vm.await { it.label == "Jul – Sep 2026" && it.tiles.isNotEmpty() }.bars.size)
    }

    /** Nov 30 is in December's first week, so it feeds avg/week, but not December's own counts. */
    @Test fun monthAverageUsesWholeEdgeWeek() = runTest {
        DayRepository(db, today).addEntries(LocalDate.of(2026, 11, 30), listOf(NewEntry("Feast", 7000)), EntrySource.MANUAL)
        val vm = vm()
        vm.setRange(TrendRange.MONTH)
        val s = vm.await { it.range == TrendRange.MONTH && it.tiles.any { t -> t.label == "avg/week" && t.value == "49,000" } }
        val tiles = s.tiles.associate { it.label to it.value }
        assertEquals("—", tiles["avg/day"])
        assertTrue(s.counts!!.endsWith("11 not logged"))
        assertEquals(31, s.bars.size)
    }

    @Test fun weightTilesWhenPeriodHasNoWeighIns() = runTest {
        val w = WeightRepository(db)
        w.add(LocalDate.of(2026, 11, 1), null, 190.0)
        w.add(LocalDate.of(2026, 11, 20), null, 186.0)
        val s = vm().await { it.weightTiles.isNotEmpty() }
        assertEquals(listOf(StatTile("−4.0 lb", "total"), StatTile("—", "change")), s.weightTiles)
        assertNull(s.weightRate)
    }

    @Test fun weightRateInThreeMonths() = runTest {
        val w = WeightRepository(db)
        w.add(LocalDate.of(2026, 10, 1), null, 190.0)
        w.add(LocalDate.of(2026, 10, 31), null, 187.0)
        w.add(LocalDate.of(2026, 12, 10), null, 186.0)
        val vm = vm()
        vm.setRange(TrendRange.THREE_MONTHS)
        val s = vm.await { it.range == TrendRange.THREE_MONTHS && it.weightRate != null }
        assertEquals("−0.4 lb a week · −1.7 lb a month", s.weightRate)
    }

    @Test fun showTodayKeepsTheRange() = runTest {
        val vm = vm()
        vm.setRange(TrendRange.MONTH)
        vm.previous()
        vm.previous()
        vm.await { it.label == "October 2026" }
        vm.showToday()
        val s = vm.await { it.label == "December 2026" && it.tiles.isNotEmpty() }
        assertEquals(TrendRange.MONTH, s.range)
        assertEquals(periodContaining(TrendRange.MONTH, date), s.period)
        assertFalse(s.canGoForward)
    }

    @Test fun showTodayInANewWeek() = runTest {
        val vm = vm()
        vm.await { it.tiles.isNotEmpty() }
        date = LocalDate.of(2026, 12, 14)
        vm.showToday()
        assertFalse(vm.await { it.label == "Dec 14 – Dec 20" && it.tiles.isNotEmpty() }.canGoForward)
    }
}
