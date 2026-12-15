package app.caloriecount.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.domain.Today
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TagRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var tags: TagRepository
    private val dec12 = LocalDate.of(2026, 12, 12)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        tags = TagRepository(db)
    }

    @After fun tearDown() { db.close() }

    private suspend fun names() = tags.observeAll().first().map { it.name }

    @Test fun addRejectsDuplicateIgnoringCase() = runTest {
        assertEquals(TagResult.OK, tags.add("🥤", "Drink"))
        assertEquals(TagResult.DUPLICATE_NAME, tags.add("☕", " drink "))
        assertEquals(TagResult.BLANK_NAME, tags.add("☕", "  "))
        assertEquals(TagResult.BAD_EMOJI, tags.add("abc", "Other"))
        assertEquals(TagResult.OK, tags.add("☕", "Tea"))
        assertEquals(listOf("Drink", "Tea"), names())
    }

    @Test fun deleteUntagsFoods() = runTest {
        tags.add("🥤", "Drink")
        val id = tags.observeAll().first().single().id
        val day = DayRepository(db, Today { dec12 })
        val e = day.addEntries(dec12, listOf(NewEntry("Cola", 100, id)), EntrySource.MANUAL).single()
        tags.delete(id)
        assertEquals(emptyList<String>(), names())
        val after = db.foodDao().byId(e.id)!!
        assertNull(after.tagId)
        assertEquals(dec12, after.date)
        assertEquals("Cola", after.name)
    }

    @Test fun moveByReorders() = runTest {
        listOf("A", "B", "C").forEach { tags.add("🍎", it) }
        val b = tags.observeAll().first()[1].id
        tags.moveBy(b, -1)
        assertEquals(listOf("B", "A", "C"), names())
        tags.moveBy(b, 5) // past the end does nothing wild
        assertEquals(listOf("A", "C", "B"), names())
        tags.moveBy(b, 1)
        assertEquals(listOf("A", "C", "B"), names())
    }

    @Test fun renameKeepsFoodsTagged() = runTest {
        tags.add("🥤", "Drink")
        val id = tags.observeAll().first().single().id
        val e = DayRepository(db, Today { dec12 }).addEntries(dec12, listOf(NewEntry("Cola", 100, id)), EntrySource.MANUAL).single()
        assertEquals(TagResult.OK, tags.update(id, "☕", "Hot drink"))
        assertEquals(TagResult.OK, tags.update(id, "☕", "HOT DRINK")) // own name is not a duplicate
        assertEquals(id, db.foodDao().byId(e.id)!!.tagId)
        assertEquals("HOT DRINK", tags.observeAll().first().single().name)
    }
}
