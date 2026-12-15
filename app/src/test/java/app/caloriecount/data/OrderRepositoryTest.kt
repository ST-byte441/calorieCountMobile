package app.caloriecount.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.DayOrder
import app.caloriecount.domain.InsertPoint
import app.caloriecount.domain.ItemRef
import app.caloriecount.domain.Today
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class OrderRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var days: DayRepository
    private lateinit var folders: FolderRepository
    private lateinit var order: OrderRepository
    private val dec11 = LocalDate.of(2026, 12, 11)
    private val dec12 = LocalDate.of(2026, 12, 12)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        days = DayRepository(db, Today { dec12 })
        folders = FolderRepository(db)
        order = OrderRepository(db)
    }

    @After fun tearDown() { db.close() }

    private suspend fun food(name: String, date: LocalDate = dec12): FoodEntry =
        days.addEntries(date, listOf(NewEntry(name, 100)), EntrySource.MANUAL).single()

    private fun f(e: FoodEntry) = ItemRef.Food(e.id)

    @Test fun applyRenumbersPerScope() = runTest {
        val a = food("A"); val b = food("B"); val c = food("C")
        val folder = folders.create("F", listOf(a.id, b.id))!!.first
        order.apply(dec12, DayOrder(listOf(f(c), ItemRef.Folder(folder.id)), mapOf(folder.id to listOf(b.id, a.id))))
        assertEquals(DayOrder(listOf(f(c), ItemRef.Folder(folder.id)), mapOf(folder.id to listOf(b.id, a.id))), order.current(dec12))
        assertEquals(listOf(0, 0, 1), listOf(c, b, a).map { db.foodDao().byId(it.id)!!.position })
        assertEquals(1, db.folderDao().byId(folder.id)!!.position)
    }

    @Test fun applyIgnoresMissingAndKeepsUnlistedAfter() = runTest {
        val a = food("A"); val b = food("B"); val c = food("C"); val other = food("Old", dec11)
        order.apply(dec12, DayOrder(listOf(f(c), ItemRef.Food(9999), ItemRef.Folder(77), f(other)), mapOf(88L to listOf(a.id))))
        assertEquals(listOf(f(c), f(a), f(b)), order.current(dec12).top)
        assertEquals(0, db.foodDao().byId(other.id)!!.position)
        assertEquals(listOf(0, 1, 2), listOf(c, a, b).map { db.foodDao().byId(it.id)!!.position })
    }

    @Test fun moveAcrossFoldersDeletesEmptyFolderAndReturnsChange() = runTest {
        val a = food("A"); val b = food("B")
        val fa = folders.create("FA", listOf(a.id))!!.first
        val fb = folders.create("FB", listOf(b.id))!!.first
        val change = order.move(dec12, f(a), InsertPoint(fb.id, 0))
        assertNotNull(change)
        assertEquals(mapOf(a.id to fa.id), change!!.before)
        assertEquals(listOf(fa), change.removed)
        assertNotNull(change.beforeOrder)
        assertEquals(listOf(fb), db.folderDao().all())
        assertEquals(DayOrder(listOf(ItemRef.Folder(fb.id)), mapOf(fb.id to listOf(a.id, b.id))), order.current(dec12))
    }

    @Test fun plainReorderReturnsNull() = runTest {
        val a = food("A"); val b = food("B"); val c = food("C")
        assertNull(order.move(dec12, f(a), InsertPoint(null, 2)))
        assertEquals(listOf(f(b), f(c), f(a)), order.current(dec12).top)
        assertNull(order.move(dec12, ItemRef.Food(9999), InsertPoint(null, 0)))
        assertTrue(db.folderDao().all().isEmpty())
    }
}
