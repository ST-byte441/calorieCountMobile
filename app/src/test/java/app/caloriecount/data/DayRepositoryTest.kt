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

    private val dumplings = Serving(500, 4.0, 5.0)

    @Test fun suggestionAddsToTodaysEntry() = runTest {
        val r = repo()
        val first = r.addSuggestion(dec12, "Coffee", Serving(5))
        val second = r.addSuggestion(dec12, "Coffee", Serving(5))
        assertNull(first.before)
        assertEquals(first.entry, second.before)
        assertEquals(listOf(second.entry), r.entries())
        assertEquals(10 to 2.0, second.entry.calories to second.entry.amount)
        r.addSuggestion(dec12, "Dumplings", dumplings)
        r.addSuggestion(dec12, "Dumplings", dumplings)
        assertEquals(1250 to 10.0, r.entries()[1].let { it.calories to it.amount })
    }

    @Test fun suggestionJoinsTheLatestMatch() = runTest {
        val r = repo()
        val a = r.add("Coffee", Serving(5))
        val b = r.add("Coffee", Serving(5))
        assertEquals(b, r.addSuggestion(dec12, "Coffee", Serving(5)).before)
        assertEquals(listOf(1.0, 2.0), r.entries().map { it.amount })
        assertEquals(a, r.entries()[0])
    }

    @Test fun nameMatchIgnoresCaseAndSpaces() = runTest {
        val r = repo()
        r.add("Iced  Latte", Serving(150))
        r.addSuggestion(dec12, "iced latte", Serving(150))
        assertEquals("Iced  Latte" to 2.0, r.entries().single().let { it.name to it.amount })
    }

    @Test fun differentLabelMakesNewEntry() = runTest {
        val r = repo()
        r.addSuggestion(dec12, "Dumplings", dumplings)
        r.addSuggestion(dec12, "Dumplings", dumplings.copy(calories = 400))
        r.addSuggestion(dec12, "Dumplings", dumplings.copy(per = 5.0))
        assertEquals(3, r.entries().size)
    }

    @Test fun otherDayMakesNewEntry() = runTest {
        val r = repo()
        r.addSuggestion(dec11, "Coffee", Serving(5))
        r.addSuggestion(dec12, "Coffee", Serving(5))
        assertEquals(1.0, r.entries(dec11).single().amount, 0.0)
        assertEquals(1.0, r.entries(dec12).single().amount, 0.0)
    }

    @Test fun overTheCapMakesNewEntry() = runTest {
        val r = repo()
        r.addSuggestion(dec12, "Feast", Serving(12000))
        r.addSuggestion(dec12, "Feast", Serving(12000))
        assertEquals(listOf(12000, 12000), r.entries().map { it.calories })
    }

    @Test fun suggestionClearsFastMark() = runTest {
        val r = repo()
        r.markFast(dec11)
        r.addSuggestion(dec11, "Coffee", Serving(5))
        assertFalse(r.isFast(dec11))
    }

    @Test fun undoRestoresExactly() = runTest {
        val r = repo()
        val first = r.addSuggestion(dec12, "Dumplings", dumplings)
        val second = r.addSuggestion(dec12, "Dumplings", dumplings)
        r.undo(second)
        assertEquals(listOf(first.entry), r.entries())
        r.undo(first)
        assertTrue(r.entries().isEmpty())
    }

    @Test fun undoAfterDeleteDoesNothing() = runTest {
        val r = repo()
        r.addSuggestion(dec12, "Coffee", Serving(5))
        val merged = r.addSuggestion(dec12, "Coffee", Serving(5))
        r.deleteEntry(merged.entry)
        r.undo(merged)
        assertTrue(r.entries().isEmpty())
    }

    private suspend fun suggested() = SuggestionRepository(db, today).quickAdd().single().serving

    @Test fun repeatedSuggestionAddsTheSamePortion() = runTest {
        val r = repo()
        r.add("Dumplings", dumplings, dec11)
        val totals = List(4) { r.addSuggestion(dec12, "Dumplings", suggested()).entry.amount }
        assertEquals(listOf(5.0, 10.0, 15.0, 20.0), totals)
        r.changeAmount(r.entries().single().id, 1)
        assertEquals(5.0, suggested().amount, 0.0)
    }

    @Test fun correctedAmountBecomesThePortion() = runTest {
        val r = repo()
        r.changeAmount(r.add("Dumplings", dumplings).id, 1)
        assertEquals(6.0, suggested().amount, 0.0)
    }

    @Test fun undoKeepsLaterTaps() = runTest {
        val r = repo()
        r.addSuggestion(dec12, "Coffee", Serving(5))
        val merged = r.addSuggestion(dec12, "Coffee", Serving(5))
        r.changeAmount(merged.entry.id, 1)
        r.undo(merged)
        assertEquals(10 to 2.0, r.entries().single().let { it.calories to it.amount })
    }

    @Test fun undoKeepsLaterEdits() = runTest {
        val r = repo()
        r.addSuggestion(dec12, "Coffee", Serving(5))
        val merged = r.addSuggestion(dec12, "Coffee", Serving(5))
        val edited = merged.entry.copy(name = "Latte").withServing(Serving(190))
        r.editEntry(merged.entry.id, "Latte", Serving(190), null)
        r.undo(merged)
        assertEquals(listOf(edited), r.entries())
    }

    @Test fun dayViewListsFolders() = runTest {
        val r = repo()
        val folder = FoodFolder(1, dec12, "Dinner", java.time.Instant.EPOCH)
        db.folderDao().insert(folder)
        val foods = listOf(r.add("Ribeye", Serving(850)), r.add("Salad", Serving(200))).map { it.copy(folderId = 1) }
        foods.forEach { db.foodDao().update(it) }
        val day = r.observeDay(dec12).first()
        assertEquals(listOf(DayItem.Folder(folder, foods)), day.items)
        assertEquals(1050, day.total)
    }

    private suspend fun folderOf(name: String, vararg foods: FoodEntry) = FolderRepository(db).create(name, foods.map { it.id })!!.first

    @Test fun deletingTheLastFoodRemovesTheFolder() = runTest {
        val r = repo()
        val a = r.add("Ribeye", Serving(850)); val b = r.add("Salad", Serving(200))
        val f = folderOf("Dinner", a, b)
        r.deleteEntry(a)
        assertEquals(listOf(f), db.folderDao().all())
        r.deleteEntry(b)
        assertTrue(db.folderDao().all().isEmpty())
    }

    @Test fun undoDeleteBringsFolderBack() = runTest {
        val r = repo()
        val a = r.add("Ribeye", Serving(850))
        val f = folderOf("Dinner", a)
        val deleted = r.deleteEntry(a)!!
        r.restoreEntry(deleted.entry, deleted.folder)
        assertEquals(listOf(f), db.folderDao().all())
        assertEquals(f.id, r.entries().single().folderId)
    }

    @Test fun restoreWithoutItsFolderIsLoose() = runTest {
        val r = repo()
        val a = r.add("Ribeye", Serving(850))
        folderOf("Dinner", a)
        r.restoreEntry(r.deleteEntry(a)!!.entry)
        assertNull(r.entries().single().folderId)
    }

    @Test fun editKeepsFolder() = runTest {
        val r = repo()
        val a = r.add("Ribeye", Serving(850))
        val f = folderOf("Dinner", a)
        r.changeAmount(a.id, 1) // after the dialog read the entry
        r.editEntry(a.id, "Steak", Serving(800), null)
        val e = r.entries().single()
        assertEquals(listOf("Steak", 800, 1.0, f.id), listOf(e.name, e.calories, e.amount, e.folderId))
        r.editEntry(999, "Nothing", Serving(1), null)
        assertEquals(listOf(e), r.entries())
    }

    @Test fun undoingAnAddRemovesAFolderLeftEmpty() = runTest {
        val r = repo()
        val add = r.addSuggestion(dec12, "Coffee", Serving(5))
        folderOf("Morning", add.entry)
        r.undo(add)
        assertTrue(r.entries().isEmpty())
        assertTrue(db.folderDao().all().isEmpty())
    }

    @Test fun addsIntoFolder() = runTest {
        val r = repo()
        val f = folderOf("Dinner", r.add("Ribeye", Serving(850)))
        val added = r.addEntries(dec12, listOf(NewEntry("Salad", 200), NewEntry("Mash", 380)), EntrySource.LLM, f.id)
        assertEquals(listOf(f.id, f.id), added.map { it.folderId })
        assertEquals(1430, (r.observeDay(dec12).first().items.single() as DayItem.Folder).total)
    }

    @Test fun missingFolderAddsLoose() = runTest {
        val r = repo()
        assertNull(r.addEntries(dec12, listOf(NewEntry("Salad", 200)), EntrySource.MANUAL, 99).single().folderId)
        assertNull(r.addSuggestion(dec12, "Coffee", Serving(5), 99).entry.folderId)
        assertNotNull(r.addSuggestion(dec12, "Coffee", Serving(5), 99).before) // joins the loose one
        val f = folderOf("Yesterday", r.add("Toast", Serving(100), dec11))
        assertNull(r.addEntries(dec12, listOf(NewEntry("Egg", 70)), EntrySource.MANUAL, f.id).single().folderId)
    }

    @Test fun suggestionStaysInItsPlace() = runTest {
        val r = repo()
        val inFolder = r.add("Coffee", Serving(5))
        val f = folderOf("Dinner", inFolder)
        val loose = r.addSuggestion(dec12, "Coffee", Serving(5))
        assertNull(loose.before)
        assertEquals(loose.entry.id, r.addSuggestion(dec12, "Coffee", Serving(5)).entry.id)
        assertEquals(inFolder.id, r.addSuggestion(dec12, "Coffee", Serving(5), f.id).entry.id)
        assertEquals(listOf(2.0, 2.0), r.entries().map { it.amount })
        val tea = r.addSuggestion(dec12, "Tea", Serving(2), f.id)
        assertEquals(f.id, tea.entry.folderId)
    }

    @Test fun addGoesToEndOfScope() = runTest {
        val r = repo()
        val a = r.addEntries(dec12, listOf(NewEntry("A", 100), NewEntry("B", 100)), EntrySource.MANUAL)
        assertEquals(listOf(0, 1), a.map { it.position })
        val folder = FolderRepository(db).create("F", listOf(a[0].id))!!.first
        val inFolder = r.addEntries(dec12, listOf(NewEntry("C", 100), NewEntry("D", 100)), EntrySource.MANUAL, folder.id)
        assertEquals(listOf(1, 2), inFolder.map { it.position })
        val loose = r.addEntries(dec12, listOf(NewEntry("E", 100)), EntrySource.MANUAL).single()
        assertEquals(2, loose.position) // after B (1) and the folder (0)
        assertEquals(loose.position, db.foodDao().byId(loose.id)!!.position)
    }

    private suspend fun tag(name: String) = TagRepository(db).run { add("\uD83C\uDF4E", name); observeAll().first().last().id }

    @Test fun rememberedTagIsNewestEntrys() = runTest {
        val r = repo()
        val a = tag("A")
        val b = tag("B")
        r.addEntries(dec10, listOf(NewEntry("Latte", Serving(190), a)), EntrySource.MANUAL)
        r.addEntries(dec11, listOf(NewEntry("latte ", Serving(190), b)), EntrySource.MANUAL)
        r.addEntries(dec12, listOf(NewEntry("Latte mocha", Serving(300), a)), EntrySource.MANUAL)
        assertEquals(b, r.rememberedTag("Latte"))
        assertNull(r.rememberedTag("Nothing"))
    }

    @Test fun rememberedTagForShortNames() = runTest {
        val r = repo()
        val a = tag("A")
        r.addEntries(dec10, listOf(NewEntry("X", Serving(10), a)), EntrySource.MANUAL)
        assertEquals(a, r.rememberedTag("x"))
    }

    @Test fun rememberedTagNullWhenTagDeleted() = runTest {
        val r = repo()
        val a = tag("A")
        r.addEntries(dec10, listOf(NewEntry("Latte", Serving(190), a)), EntrySource.MANUAL)
        db.foodDao().clearTag(a)
        db.tagDao().delete(db.tagDao().byId(a)!!)
        assertNull(r.rememberedTag("Latte"))
    }

    @Test fun addWithDeletedTagStoresNull() = runTest {
        val r = repo()
        val a = tag("A")
        db.tagDao().delete(db.tagDao().byId(a)!!)
        val e = r.addEntries(dec10, listOf(NewEntry("Latte", Serving(190), a)), EntrySource.MANUAL).single()
        assertNull(e.tagId)
        assertNull(db.foodDao().byId(e.id)!!.tagId)
    }

    @Test fun editWithDeletedTagStoresNull() = runTest {
        val r = repo()
        val a = tag("A")
        val e = r.addEntries(dec12, listOf(NewEntry("Latte", Serving(190), a)), EntrySource.MANUAL).single()
        db.foodDao().clearTag(a)
        db.tagDao().delete(db.tagDao().byId(a)!!)
        r.editEntry(e.id, "Latte", Serving(190), a)
        assertNull(db.foodDao().byId(e.id)!!.tagId)
    }

    @Test fun rememberedTagBlankNameIsNull() = runTest {
        val r = repo()
        val a = tag("A")
        r.addEntries(dec10, listOf(NewEntry("X", Serving(10), a)), EntrySource.MANUAL)
        assertNull(r.rememberedTag(""))
        assertNull(r.rememberedTag("   "))
    }

    @Test fun rememberedTagSymbolOnlyName() = runTest {
        val r = repo()
        val a = tag("A")
        r.addEntries(dec10, listOf(NewEntry("--", Serving(10), a)), EntrySource.MANUAL)
        assertEquals(a, r.rememberedTag("--"))
    }

    @Test fun rememberedTagTieBreaksOnHighestId() = runTest {
        val r = repo()
        val a = tag("A")
        val b = tag("B")
        val at = java.time.Instant.parse("2026-12-10T12:00:00Z")
        db.foodDao().insertAll(listOf(
            FoodEntry(id = 1, date = dec10, name = "Latte", calories = 1, source = EntrySource.MANUAL, createdAt = at, tagId = a),
            FoodEntry(id = 2, date = dec10, name = "Latte", calories = 1, source = EntrySource.MANUAL, createdAt = at, tagId = b),
        ))
        assertEquals(b, r.rememberedTag("Latte"))
    }

    @Test fun restoreDropsDeletedTag() = runTest {
        val r = repo()
        val a = tag("A")
        val e = r.addEntries(dec12, listOf(NewEntry("Latte", Serving(190), a)), EntrySource.MANUAL).single()
        r.deleteEntry(e)
        db.tagDao().delete(db.tagDao().byId(a)!!)
        r.restoreEntry(e)
        assertNull(db.foodDao().byId(e.id)!!.tagId)
    }

    @Test fun editAndSuggestionCarryTag() = runTest {
        val r = repo()
        val a = tag("A")
        val e = r.addEntries(dec12, listOf(NewEntry("Latte", 190)), EntrySource.MANUAL).single()
        r.editEntry(e.id, "Latte", Serving(190), a)
        assertEquals(a, db.foodDao().byId(e.id)!!.tagId)
        r.editEntry(e.id, "Latte", Serving(190), null)
        assertNull(db.foodDao().byId(e.id)!!.tagId)
        val added = r.addSuggestion(dec11, "Tea", Serving(5), null, a)
        assertEquals(a, added.entry.tagId)
    }
    /** A folder "Lunch" on dec12 after a loose food, holding A (added first) and B, and a later loose food. */
    private suspend fun lunch(r: DayRepository): Pair<FoodFolder, List<FoodEntry>> {
        val loose = r.addEntries(dec12, listOf(NewEntry("Before", 10)), EntrySource.MANUAL)
        val a = r.addEntries(dec12, listOf(NewEntry("A", 100)), EntrySource.MANUAL).single()
        val b = r.addEntries(dec12, listOf(NewEntry("B", Serving(200, 2.0, 3.0), tag("Meal"))), EntrySource.MANUAL).single()
        val folder = FolderRepository(db).create("Lunch", listOf(a.id, b.id))!!.first
        r.addEntries(dec12, listOf(NewEntry("After", 20)), EntrySource.MANUAL)
        assertEquals(1, loose.size)
        return db.folderDao().byId(folder.id)!! to db.foodDao().inFolder(folder.id)
    }

    @Test fun replaceKeepsFolderPlaceAndEarliestTime() = runTest {
        var now = java.time.Instant.parse("2026-12-12T08:00:00Z")
        val r = DayRepository(db, today) { now }
        val (folder, before) = lunch(r)
        val earliest = before.minOf { it.createdAt }
        now = java.time.Instant.parse("2026-12-12T20:00:00Z")
        val order = r.observeDay(dec12).first().items
        val t = tag("Snack")
        val result = r.replaceFolderFoods(folder.id, listOf(NewEntry("X", 300, t), NewEntry("Y", Serving(50, 1.0, 2.0)), NewEntry("Z", 5)))!!
        assertEquals(folder, result.folder)
        assertEquals(before.toSet(), result.removed.toSet())
        assertEquals(db.folderDao().byId(folder.id), folder) // same id, name and place
        val inside = db.foodDao().inFolder(folder.id).sortedBy { it.position }
        assertEquals(listOf("X", "Y", "Z"), inside.map { it.name })
        assertEquals(listOf(0, 1, 2), inside.map { it.position })
        assertEquals(result.added.toSet(), inside.toSet())
        assertTrue(inside.all { it.createdAt == earliest && it.source == EntrySource.LLM && it.date == dec12 })
        assertEquals(listOf(t, null, null), inside.map { it.tagId })
        assertEquals(100, inside[1].calories)
        before.forEach { assertNull(db.foodDao().byId(it.id)) }
        val after = r.observeDay(dec12).first().items
        assertEquals(order.map { it::class to (it as? DayItem.Folder)?.folder?.id }, after.map { it::class to (it as? DayItem.Folder)?.folder?.id })
        assertEquals(listOf("Before", "After"), r.observeDay(dec12).first().entries.filter { it.folderId == null }.map { it.name })
    }

    @Test fun replaceUsesFoodsAtSaveTime() = runTest {
        val r = repo()
        val (folder, before) = lunch(r)
        // Changes made after the re-estimate was opened: one food edited, one added, one moved out.
        r.editEntry(before[0].id, "A edited", Serving(111), null)
        val late = r.addEntries(dec12, listOf(NewEntry("Late", 40)), EntrySource.MANUAL, folder.id).single()
        FolderRepository(db).move(before[1].id, null)
        val result = r.replaceFolderFoods(folder.id, listOf(NewEntry("New", 500)))!!
        assertEquals(setOf("A edited", "Late"), result.removed.map { it.name }.toSet())
        assertEquals(111, result.removed.first { it.id == before[0].id }.calories)
        assertNotNull(db.foodDao().byId(before[1].id)) // moved out, so it isn't replaced
        assertNull(db.foodDao().byId(late.id))
        assertEquals(listOf("New"), db.foodDao().inFolder(folder.id).map { it.name })
        val names = r.observeDay(dec12).first().entries.map { it.name }.sorted()
        assertEquals(listOf("After", "B", "Before", "New"), names)
    }

    @Test fun undoReplaceRestoresExactly() = runTest {
        val r = repo()
        val (folder, before) = lunch(r)
        val dayBefore = r.observeDay(dec12).first()
        val result = r.replaceFolderFoods(folder.id, listOf(NewEntry("X", 300), NewEntry("Y", 50)))!!
        r.undoReplace(result)
        val day = r.observeDay(dec12).first()
        assertEquals(dayBefore.entries.toSet(), day.entries.toSet())
        assertEquals(dayBefore.items, day.items)
        assertEquals(before.toSet(), db.foodDao().inFolder(folder.id).toSet())
        result.added.forEach { assertNull(db.foodDao().byId(it.id)) }

        // The folder deleted meanwhile comes back with its id, name and place.
        val again = r.replaceFolderFoods(folder.id, listOf(NewEntry("X", 300)))!!
        r.deleteEntry(again.added.single())
        assertNull(db.folderDao().byId(folder.id))
        r.undoReplace(again)
        assertEquals(folder, db.folderDao().byId(folder.id))
        assertEquals(dayBefore.items, r.observeDay(dec12).first().items)
    }

    @Test fun replaceOnGoneFolderIsNull() = runTest {
        val r = repo()
        val (folder, before) = lunch(r)
        assertNull(r.replaceFolderFoods(folder.id, emptyList()))
        assertEquals(before.toSet(), db.foodDao().inFolder(folder.id).toSet())
        FolderRepository(db).ungroup(folder.id)
        val dayBefore = r.observeDay(dec12).first().entries
        assertNull(r.replaceFolderFoods(folder.id, listOf(NewEntry("X", 300))))
        assertEquals(dayBefore, r.observeDay(dec12).first().entries)
    }

    @Test fun repeatsAndUndoKeepFractionsExact() = runTest {
        val r = repo()
        val third = parseServing("900", "2", "1/3")!!
        val adds = List(3) { r.addSuggestion(dec12, "Pie", third) }
        assertEquals(1.0, adds.last().entry.amount, 0.0)
        assertEquals(450, adds.last().entry.calories)
        r.changeAmount(adds.last().entry.id, 1)
        r.undo(adds.last())
        val left = r.observeDay(dec12).first().entries.single()
        assertEquals("1 2/3", formatAmount(left.amount))
        assertEquals(parseAmount("5/3")!!, left.amount, 0.0)
    }
}
