package app.caloriecount.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.domain.Today
import kotlinx.coroutines.flow.first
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
class FolderRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var days: DayRepository
    private lateinit var folders: FolderRepository
    private val dec11 = LocalDate.of(2026, 12, 11)
    private val dec12 = LocalDate.of(2026, 12, 12)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        days = DayRepository(db, Today { dec12 })
        folders = FolderRepository(db)
    }

    @After fun tearDown() { db.close() }

    private suspend fun food(name: String, date: LocalDate = dec12): FoodEntry =
        days.addEntries(date, listOf(NewEntry(name, 100)), EntrySource.MANUAL).single()

    private suspend fun folder(name: String, vararg foods: FoodEntry): FoodFolder = folders.create(name, foods.map { it.id })!!.first

    /** The day as text: loose foods by name, folders as "Name[foods]". */
    private suspend fun list(date: LocalDate = dec12): String = days.observeDay(date).first().items.joinToString(" ") {
        when (it) {
            is app.caloriecount.domain.DayItem.Food -> it.entry.name
            is app.caloriecount.domain.DayItem.Folder -> "${it.folder.name}[${it.entries.joinToString(" ") { e -> e.name }}]"
        }
    }

    @Test fun createPutsFoodsTogether() = runTest {
        val a = food("Ribeye"); food("Tea"); val b = food("Salad")
        val f = folder("Dinner", a, b)
        assertEquals("Dinner[Ribeye Salad] Tea", list())
        assertEquals(dec12, f.date)
    }

    @Test fun blankNameBecomesFolderAndNamesAreTrimmed() = runTest {
        assertEquals("Folder", folder("  ", food("A")).name)
        val f = folder(" Dinner out ", food("B"))
        assertEquals("Dinner out", f.name)
        folders.rename(f.id, "  Lunch ")
        assertEquals("Folder[A] Lunch[B]", list())
        folders.rename(f.id, " ")
        assertEquals("Folder[A] Folder[B]", list())
    }

    @Test fun moveInAndOut() = runTest {
        val a = food("A"); val b = food("B")
        val f = folder("F", a)
        assertNotNull(folders.move(b.id, f.id))
        assertEquals("F[A B]", list())
        assertNotNull(folders.move(a.id, null))
        assertEquals("F[B] A", list())
    }

    @Test fun movingTheLastFoodOutRemovesTheFolder() = runTest {
        val a = food("A")
        folder("F", a)
        folders.move(a.id, null)
        assertEquals("A", list())
        assertTrue(db.folderDao().all().isEmpty())
    }

    @Test fun ungroupKeepsFoods() = runTest {
        val f = folder("F", food("A"), food("B"))
        assertNotNull(folders.ungroup(f.id))
        assertEquals("A B", list())
        assertTrue(db.folderDao().all().isEmpty())
    }

    @Test fun otherDayIsRefused() = runTest {
        val a = food("A"); val old = food("Old", dec11)
        assertNull(folders.create("F", listOf(a.id, old.id)))
        val f = folder("F", a)
        assertNull(folders.move(old.id, f.id))
        assertEquals("F[A]", list())
        assertEquals("Old", list(dec11))
        assertEquals(1, db.folderDao().all().size)
    }

    @Test fun nothingToDoReturnsNull() = runTest {
        val a = food("A"); val f = folder("F", a)
        assertNull(folders.move(a.id, f.id))
        assertNull(folders.move(food("B").id, null))
        assertNull(folders.move(a.id, 99))
        assertNull(folders.move(99, f.id))
        assertNull(folders.create("G", listOf(a.id, 99)))
        assertNull(folders.create("G", emptyList()))
        assertNull(folders.ungroup(99))
        folders.rename(99, "G")
        assertEquals("F[A] B", list())
    }

    @Test fun undoCreate() = runTest {
        val a = food("A"); val b = food("B")
        folder("Old", a)
        val change = folders.create("New", listOf(b.id, a.id))!!.second
        assertEquals("New[B A]", list())
        folders.undo(change)
        assertEquals("Old[A] B", list())
        assertEquals(1, db.folderDao().all().size)
    }

    @Test fun undoMove() = runTest {
        val a = food("A"); val b = food("B"); val c = food("C")
        folder("F", a, b); val g = folder("G", c)
        folders.undo(folders.move(a.id, g.id)!!)
        assertEquals("F[A B] G[C]", list())
    }

    @Test fun undoUngroupRestoresNameAndFoods() = runTest {
        val f = folder("F", food("A"), food("B"))
        folders.undo(folders.ungroup(f.id)!!)
        assertEquals("F[A B]", list())
        assertEquals(listOf(f), db.folderDao().all())
    }

    @Test fun undoMoveOfLastFoodBringsFolderBack() = runTest {
        val a = food("A"); val f = folder("F", a)
        folders.undo(folders.move(a.id, null)!!)
        assertEquals(listOf(f), db.folderDao().all())
        assertEquals("F[A]", list())
    }

    @Test fun undoKeepsAmountChanges() = runTest {
        val a = food("A"); val f = folder("F", food("B"))
        val change = folders.move(a.id, f.id)!!
        days.changeAmount(a.id, 1)
        folders.undo(change)
        val back = db.foodDao().byId(a.id)!!
        assertEquals(Triple(null, 200, 2.0), Triple(back.folderId, back.calories, back.amount))
    }

    @Test fun undoSkipsDeletedFoods() = runTest {
        val a = food("A"); val b = food("B"); val f = folder("F", a, b)
        val change = folders.ungroup(f.id)!!
        days.deleteEntry(a)
        folders.undo(change)
        assertEquals("F[B]", list())
        val again = folders.ungroup(f.id)!!
        days.deleteEntry(b)
        folders.undo(again)
        assertEquals("", list())
        assertTrue(db.folderDao().all().isEmpty())
    }

    @Test fun createTakesTargetsPlace() = runTest {
        val a = food("A"); val b = food("B"); val c = food("C"); val d = food("D")
        folders.create("F", listOf(c.id, a.id))
        assertEquals("B F[C A] D", list())
    }

    @Test fun moveIntoGoesToEnd() = runTest {
        val a = food("A"); val b = food("B"); val c = food("C")
        val f = folder("F", a, b)
        folders.move(c.id, f.id)
        assertEquals("F[A B C]", list())
    }

    @Test fun moveIntoFolderWithoutFoodsDoesNotThrow() = runTest {
        val a = food("A")
        val id = db.folderDao().insert(FoodFolder(date = dec12, name = "Empty", createdAt = java.time.Instant.EPOCH))
        folders.move(a.id, id)
        assertEquals(id, db.foodDao().byId(a.id)!!.folderId)
    }

    @Test fun takeOutLandsAfterFolder() = runTest {
        val x = food("X"); val a = food("A"); val b = food("B"); val y = food("Y")
        val f = folder("F", a, b)
        assertEquals("X F[A B] Y", list())
        folders.move(a.id, null)
        assertEquals("X F[B] A Y", list())
        folders.move(b.id, null)
        assertEquals("X B A Y", list())
    }

    @Test fun ungroupKeepsFolderPlace() = runTest {
        val x = food("X"); val a = food("A"); val b = food("B"); val y = food("Y")
        val f = folders.create("F", listOf(b.id, a.id))!!.first
        assertEquals("X F[B A] Y", list())
        folders.ungroup(f.id)
        assertEquals("X B A Y", list())
    }

    @Test fun undoRestoresOrder() = runTest {
        val x = food("X"); val a = food("A"); val b = food("B"); val y = food("Y")
        val f = folders.create("F", listOf(b.id, a.id))!!.first
        folders.undo(folders.ungroup(f.id)!!)
        assertEquals("X F[B A] Y", list())
        folders.undo(folders.move(b.id, null)!!)
        assertEquals("X F[B A] Y", list())
        folders.undo(folders.move(a.id, null)!!)
        assertEquals("X F[B A] Y", list())
    }
}
