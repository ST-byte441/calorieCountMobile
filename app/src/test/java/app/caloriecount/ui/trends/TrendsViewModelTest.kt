package app.caloriecount.ui.trends

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.DayRepository
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.domain.Today
import app.caloriecount.domain.TrendRange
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TrendsViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var file: File
    private val today = Today { LocalDate.of(2026, 12, 12) }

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
        val s0 = vm.await { it.summary.isNotEmpty() }
        assertFalse(s0.canGoForward)
        assertEquals("Dec 7 – Dec 13", s0.label)
        assertEquals(7, s0.bars.size)

        vm.next() // no-op on current period
        assertEquals("Dec 7 – Dec 13", vm.await { it.summary.isNotEmpty() }.label)

        vm.previous()
        val prev = vm.await { it.label == "Nov 30 – Dec 6" && it.summary.isNotEmpty() }
        assertTrue(prev.canGoForward)

        vm.next()
        assertFalse(vm.await { it.label == "Dec 7 – Dec 13" && it.summary.isNotEmpty() }.canGoForward)

        vm.setRange(TrendRange.MONTH)
        val m = vm.await { it.range == TrendRange.MONTH && it.summary.isNotEmpty() }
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
}
