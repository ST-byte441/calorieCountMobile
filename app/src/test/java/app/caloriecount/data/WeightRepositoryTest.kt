package app.caloriecount.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.*
import app.caloriecount.domain.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class WeightRepositoryTest {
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

    @Test fun addReturnsIdAndRounds() = runTest {
        val w = WeightRepository(db)
        val log = w.add(dec12, 418, 182.46)
        assertEquals(182.5, log.weightLb, 0.0)
        assertEquals(418, log.minuteOfDay)
        assertEquals(listOf(log), w.observeDay(dec12).first())
        assertTrue(log.id > 0)
    }

    @Test fun updateWeightKeepsDateAndTime() = runTest {
        val w = WeightRepository(db)
        val log = w.add(dec11, 418, 180.0)
        assertEquals(179.3, w.updateWeight(log.id, 179.25)!!, 0.0)
        assertNull(w.updateWeight(9999, 180.0))
        assertEquals(listOf(log.copy(weightLb = 179.3)), w.observeDay(dec11).first())
        assertTrue(w.observeDay(dec12).first().isEmpty())
    }

    @Test fun restoreKeepsId() = runTest {
        val w = WeightRepository(db)
        val log = w.add(dec11, null, 181.5)
        w.delete(log.id)
        assertTrue(w.observeDay(dec11).first().isEmpty())
        w.restore(log)
        assertEquals(listOf(log), w.observeDay(dec11).first())
    }

    @Test fun severalPerDayInOrderAndOutOfRangeThrows() = runTest {
        val w = WeightRepository(db)
        w.add(dec12, 900, 180.0)
        w.add(dec12, null, 181.0)
        w.add(dec12, 400, 182.0)
        assertEquals(listOf(181.0, 182.0, 180.0), w.observeDay(dec12).first().map { it.weightLb })
        assertEquals(3, w.observeBetween(Period(dec7, dec12)).first().size)
        try { w.add(dec12, null, 20.0); fail("expected IllegalArgumentException") } catch (_: IllegalArgumentException) {}
    }

    @Test fun firstAndLastEverFollowWeighInOrder() = runTest {
        val w = WeightRepository(db)
        val dec1 = LocalDate.of(2026, 12, 1)
        w.add(dec1, 6 * 60, 189.0)
        w.add(dec1, null, 190.0)
        w.add(dec10, 21 * 60, 183.0)
        w.add(dec10, 7 * 60, 182.0)
        val (first, last) = w.observeFirstAndLast().first()
        assertEquals(190.0, first!!.weightLb, 0.0)
        assertEquals(183.0, last!!.weightLb, 0.0)
    }

    @Test fun firstAndLastEverUpdatesLive() = runTest {
        val w = WeightRepository(db)
        val a = w.add(dec7, null, 185.0)
        val b = w.add(dec11, null, 183.0)
        assertEquals(b, w.observeFirstAndLast().first().second)
        w.delete(b.id)
        assertEquals(a to a, w.observeFirstAndLast().first())
        w.delete(a.id)
        assertEquals(null to null, w.observeFirstAndLast().first())
    }
}
