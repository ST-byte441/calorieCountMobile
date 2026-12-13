package app.caloriecount.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.*
import app.caloriecount.domain.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class SuggestionRepositoryTest {
    private lateinit var db: AppDatabase
    private val dec12 = LocalDate.of(2026, 12, 12)
    private val today = Today { dec12 }

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun tearDown() { db.close() }

    private suspend fun add(name: String, cal: Int, date: LocalDate) {
        db.foodDao().insertAll(listOf(FoodEntry(date = date, name = name, calories = cal, source = EntrySource.MANUAL, createdAt = Instant.EPOCH)))
    }

    @Test fun suggestWithSymbolsDoesNotThrow() = runTest {
        add("Latte, 16 fl oz", 190, dec12)
        add("Bagel", 300, dec12)
        val r = SuggestionRepository(db, today)
        assertEquals(listOf("Latte, 16 fl oz"), r.suggest("\"lat*-").map { it.name })
        assertTrue(r.suggest("*").isEmpty())
    }

    @Test fun hideRemovesFromSuggestAndQuickAdd() = runTest {
        add("Latte, 16 fl oz", 190, dec12)
        add("Old thing", 100, dec12.minusDays(100))
        val r = SuggestionRepository(db, today)
        assertEquals(listOf("Latte, 16 fl oz"), r.quickAdd().map { it.name })
        r.hide("  LATTE, 16 fl oz")
        assertTrue(r.suggest("latte").isEmpty())
        assertTrue(r.quickAdd().isEmpty())
    }
}
