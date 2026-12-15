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
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class WeightViewModelTest {
    private lateinit var db: AppDatabase
    private val dec11 = LocalDate.of(2026, 12, 11)
    private val dec12 = LocalDate.of(2026, 12, 12)

    private val created = mutableListOf<WeightViewModel>()
    private fun vm() = WeightViewModel(WeightRepository(db)).also { created += it }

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

    private suspend fun WeightViewModel.await(p: (List<WeightLog>) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(10_000) { entries.first(p) } }

    @Test fun parsesInput() {
        assertEquals(182.0, parseWeightInput("182")!!, 0.0)
        assertEquals(182.4, parseWeightInput(" 182.4 ")!!, 0.0)
        assertEquals(182.4, parseWeightInput("182,4")!!, 0.0)
        for (bad in listOf("", "abc", "0", "1200")) assertNull(bad, parseWeightInput(bad))
    }

    @Test fun logSameDateKeepsBoth() = runTest {
        val vm = vm()
        vm.show(dec12)
        assertTrue(vm.log("180", dec12))
        assertTrue(vm.log("179,2", dec12))
        assertEquals(listOf(180.0, 179.2), vm.await { it.size == 2 }.map { it.weightLb })
    }

    @Test fun invalidInputLogsNothing() = runTest {
        val vm = vm()
        assertFalse(vm.log("abc", dec12))
        assertTrue(vm.entries.value.isEmpty())
    }

    @Test fun showsOnlyTheSelectedDay() = runTest {
        val vm = vm()
        vm.log("181", dec11)
        vm.log("180", dec12)
        vm.show(dec12)
        assertEquals(listOf(dec12), vm.await { it.size == 1 && it[0].date == dec12 }.map { it.date })
    }

    @Test fun updateKeepsDate() = runTest {
        val vm = vm()
        vm.show(dec11)
        vm.log("181", dec11)
        val id = vm.await { it.size == 1 }.single().id
        assertTrue(vm.update(id, "180.5"))
        assertEquals(listOf(dec11 to 180.5), vm.await { it.single().weightLb == 180.5 }.map { it.date to it.weightLb })
    }

    @Test fun deleteThenUndoRestores() = runTest {
        val vm = vm()
        vm.show(dec11)
        vm.log("181.5", dec11)
        val entry = vm.await { it.size == 1 }.single()
        vm.delete(entry)
        vm.await { it.isEmpty() }
        vm.undoDelete()
        assertEquals(listOf(entry), vm.await { it.size == 1 })
    }
}
