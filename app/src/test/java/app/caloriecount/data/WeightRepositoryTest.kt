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

    @Test fun logRoundsHalfUpToOneDecimal() = runTest {
        val w = WeightRepository(db)
        w.log(dec12, 182.45)
        assertEquals(listOf(WeightEntry(dec12, 182.5)), w.observeAll().first())
    }

    @Test fun secondLogSameDayReplaces() = runTest {
        val w = WeightRepository(db)
        w.log(dec12, 180.0)
        w.log(dec12, 179.2)
        assertEquals(listOf(WeightEntry(dec12, 179.2)), w.observeAll().first())
        assertEquals(1, w.observeBetween(Period(dec7, dec12)).first().size)
    }

    @Test fun outOfRangeThrowsAndDeleteWorks() = runTest {
        val w = WeightRepository(db)
        try { w.log(dec12, 20.0); fail("expected IllegalArgumentException") } catch (_: IllegalArgumentException) {}
        w.log(dec12, 180.0)
        w.delete(dec12)
        assertTrue(w.observeAll().first().isEmpty())
    }
}
