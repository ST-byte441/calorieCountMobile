package app.caloriecount.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.*
import app.caloriecount.domain.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DayRepositoryTest {
    private lateinit var db: AppDatabase
    private val dec7 = LocalDate.of(2026, 12, 7)
    private val dec10 = LocalDate.of(2026, 12, 10)
    private val dec11 = LocalDate.of(2026, 12, 11)
    private val dec12 = LocalDate.of(2026, 12, 12)
    private val today = Today { dec12 }

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun tearDown() { db.close() }

    private fun repo() = DayRepository(db, today)

    @Test fun addingFoodToFastDayRemovesFastMark() = runTest {
        val r = repo()
        assertTrue(r.markFast(dec11))
        val added = r.addEntries(dec11, listOf(NewEntry("Broth, 1 cup", 15)), EntrySource.MANUAL)
        val day = r.observeDay(dec11).first()
        assertEquals(DayState.LOGGED, day.state)
        assertFalse(r.isFast(dec11))
        assertEquals(1, added.size)
        assertNotEquals(0L, added[0].id)
        assertEquals(added, day.entries)
    }

    @Test fun markFastRefusedWhenDayHasEntries() = runTest {
        val r = repo()
        r.addEntries(dec11, listOf(NewEntry("Toast", 100)), EntrySource.MANUAL)
        assertFalse(r.markFast(dec11))
        assertEquals(DayState.LOGGED, r.observeDay(dec11).first().state)
        assertFalse(r.isFast(dec11))
    }

    @Test fun observeDayStatesAndOver() = runTest {
        val r = repo()
        GoalRepository(db, today).setGoal(2000)
        r.addEntries(dec12, listOf(NewEntry("Lunch", 1360), NewEntry("Dinner", 900)), EntrySource.MANUAL)
        val day = r.observeDay(dec12).first()
        assertEquals(2260, day.total)
        assertEquals(2000, day.goal)
        assertTrue(day.isOver)
        db.foodDao().deleteAll()
        assertEquals(DayState.EMPTY_TODAY, r.observeDay(dec12).first().state)
        assertEquals(DayState.MISSING, r.observeDay(dec10).first().state)
    }

    @Test fun invalidEntryWritesNothing() = runTest {
        val r = repo()
        try {
            r.addEntries(dec12, listOf(NewEntry("Toast", 100), NewEntry("  ", 50)), EntrySource.MANUAL)
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {}
        assertTrue(r.observeDay(dec12).first().entries.isEmpty())
    }

    @Test fun outOfRangeCaloriesWriteNothing() = runTest {
        val r = repo()
        try {
            r.addEntries(dec12, listOf(NewEntry("Toast", 100), NewEntry("Feast", 20001)), EntrySource.MANUAL)
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {}
        assertTrue(r.observeDay(dec12).first().entries.isEmpty())
    }

    @Test fun namesAreTrimmed() = runTest {
        val added = repo().addEntries(dec12, listOf(NewEntry("  Toast ", 100)), EntrySource.LLM)
        assertEquals("Toast", added[0].name)
        assertEquals(EntrySource.LLM, added[0].source)
    }

    @Test fun deleteThenRestoreKeepsId() = runTest {
        val r = repo()
        val e = r.addEntries(dec12, listOf(NewEntry("Toast", 100)), EntrySource.MANUAL).single()
        r.deleteEntry(e)
        assertTrue(r.observeDay(dec12).first().entries.isEmpty())
        r.restoreEntry(e)
        assertEquals(listOf(e), r.observeDay(dec12).first().entries)
    }

    @Test fun restoreClearsFastMark() = runTest {
        val r = repo()
        val e = r.addEntries(dec11, listOf(NewEntry("Toast", 100)), EntrySource.MANUAL).single()
        r.deleteEntry(e)
        assertTrue(r.markFast(dec11))
        assertEquals(DayState.FAST, r.observeDay(dec11).first().state)
        r.restoreEntry(e)
        assertEquals(DayState.LOGGED, r.observeDay(dec11).first().state)
        assertFalse(r.isFast(dec11))
    }

    private suspend fun DayRepository.add(name: String, serving: Serving, date: LocalDate = dec12) =
        addEntries(date, listOf(NewEntry(name, serving)), EntrySource.MANUAL).single()

    private suspend fun DayRepository.entries(date: LocalDate = dec12) = observeDay(date).first().entries

    @Test fun storesServingAndTotal() = runTest {
        val r = repo()
        r.add("Dumplings", Serving(500, 4.0, 5.0))
        val e = r.entries().single()
        assertEquals(625, e.calories)
        assertEquals(Serving(500, 4.0, 5.0), e.serving)
        assertEquals(625, r.observeDay(dec12).first().total)
    }

    @Test fun changeAmountUpdatesTotal() = runTest {
        val r = repo()
        val id = r.add("Dumplings", Serving(500, 4.0, 5.0)).id
        r.changeAmount(id, 1)
        assertEquals(750 to 6.0, r.entries().single().let { it.calories to it.amount })
        r.changeAmount(id, -1)
        assertEquals(625 to 5.0, r.entries().single().let { it.calories to it.amount })
    }

    @Test fun fastTapsAllCount() = runTest {
        val r = repo()
        val id = r.add("Coffee", Serving(5)).id
        List(10) { async(kotlinx.coroutines.Dispatchers.Default) { r.changeAmount(id, 1) } }.awaitAll()
        assertEquals(55 to 11.0, r.entries().single().let { it.calories to it.amount })
    }

    @Test fun changeAmountStopsAtLimits() = runTest {
        val r = repo()
        val coffee = r.add("Coffee", Serving(5))
        val feast = r.add("Feast", Serving(20000))
        r.changeAmount(coffee.id, -1)
        r.changeAmount(feast.id, 1)
        r.changeAmount(999, 1)
        assertEquals(listOf(coffee, feast), r.entries())
    }
}
