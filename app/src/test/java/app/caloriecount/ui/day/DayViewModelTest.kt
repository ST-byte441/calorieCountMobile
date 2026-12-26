package app.caloriecount.ui.day

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.DayRepository
import app.caloriecount.data.FolderRepository
import app.caloriecount.data.NewEntry
import app.caloriecount.data.OrderRepository
import app.caloriecount.domain.InsertPoint
import app.caloriecount.domain.ItemRef
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.withServing
import app.caloriecount.domain.CalendarMark
import app.caloriecount.domain.DayItem
import app.caloriecount.domain.DayState
import app.caloriecount.domain.Serving
import app.caloriecount.domain.Today
import app.caloriecount.settings.Handedness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.test.StandardTestDispatcher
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
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DayViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: DayRepository
    private val dec10 = LocalDate.of(2026, 12, 10)
    private val dec11 = LocalDate.of(2026, 12, 11)
    private val dec12 = LocalDate.of(2026, 12, 12)
    private val dec13 = LocalDate.of(2026, 12, 13)
    private var now = dec12
    private val today = Today { now }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = DayRepository(db, today)
    }

    @After fun tearDown() {
        created.forEach { it.viewModelScope.cancel() }
        Thread.sleep(50)
        db.close()
        Dispatchers.resetMain()
    }

    private val created = mutableListOf<DayViewModel>()

    private val openFolders = MutableStateFlow<Set<Long>>(emptySet())

    private fun vm(date: LocalDate = dec12) =
        DayViewModel(repo, FolderRepository(db), OrderRepository(db), today, date, openFolders, db.tagDao().observeAll()).also { created += it }

    private suspend fun DayViewModel.await(p: (DayUiState) -> Boolean): DayUiState =
        withContext(Dispatchers.Default) { withTimeout(10_000) { state.first(p) } }

    /** Each day gets its own view model; it must start with the owner's handedness, not draw the handle on the wrong side first. */
    @Test fun handednessIsTheSharedValueFromTheStart() {
        Dispatchers.setMain(StandardTestDispatcher()) // nothing queued on Main has run yet
        val shared = MutableStateFlow(Handedness.LEFT)
        val v = DayViewModel(
            repo, FolderRepository(db), OrderRepository(db), today, dec12, openFolders, db.tagDao().observeAll(), handedness = shared,
        ).also { created += it }
        assertEquals(Handedness.LEFT, v.handedness.value)
    }

    @Test fun overGoalState() = runTest {
        repo.addEntries(dec12, listOf(NewEntry("Pizza", 1500), NewEntry("Pasta", 750)), EntrySource.MANUAL)
        val s = vm().await { it.entries.size == 2 }
        assertEquals(2250, s.total)
        assertTrue(s.isOver)
        assertEquals("+250 over", s.remaining)
        assertEquals(2000, s.goal)
    }

    @Test fun addOnFastDayNeedsConfirm() = runTest {
        repo.markFast(dec11)
        val v = vm(dec11)
        v.await { it.state == DayState.FAST }
        assertFalse(v.requestAddFood())
        assertTrue(v.await { it.confirmAddOnFastDay }.confirmAddOnFastDay)
        v.dismissFastDayConfirm()
        assertFalse(v.await { true }.confirmAddOnFastDay)
        assertTrue(v.requestAddFood().not())
        v.confirmAddOnFastDay()
        assertFalse(v.await { true }.confirmAddOnFastDay)
    }

    @Test fun addOnNormalDayOpensSheet() = runTest {
        val v = vm()
        v.await { it.state == DayState.EMPTY_TODAY }
        assertTrue(v.requestAddFood())
    }

    @Test fun deleteUndoRestores() = runTest {
        val e = repo.addEntries(dec12, listOf(NewEntry("Toast", 100)), EntrySource.MANUAL)[0]
        val v = vm()
        v.await { it.entries.size == 1 }
        v.delete(e)
        assertEquals(DayState.EMPTY_TODAY, v.await { it.entries.isEmpty() }.state)
        v.undoDelete()
        assertEquals(listOf(e), v.await { it.entries.size == 1 }.entries)
    }

    @Test fun deleteUndoKeepsLatestAmount() = runTest {
        val e = repo.addEntries(dec12, listOf(NewEntry("Coffee", 5)), EntrySource.MANUAL)[0]
        val v = vm()
        v.await { it.entries.size == 1 }
        v.changeAmount(e, 1)
        v.delete(e) // still the row from before the tap
        v.await { it.entries.isEmpty() }
        v.undoDelete()
        val back = v.await { it.entries.size == 1 }.entries.single()
        assertEquals(e.withServing(Serving(5, 1.0, 2.0)), back)
    }

    @Test fun undoAddedTakesBackTheMerge() = runTest {
        val first = repo.addSuggestion(dec12, "Coffee", Serving(5))
        val second = repo.addSuggestion(dec12, "Coffee", Serving(5))
        val v = vm()
        v.await { it.total == 10 }
        v.undoAdded(second)
        assertEquals(listOf(first.entry), v.await { it.total == 5 }.entries)
    }

    @Test fun editEntry() = runTest {
        val e = repo.addEntries(dec12, listOf(NewEntry("Latte", 190)), EntrySource.LLM)[0]
        val v = vm()
        v.await { it.entries.size == 1 }
        assertTrue(v.updateEntry(e, "Latte, 12 fl oz", "150", "", ""))
        val changed = v.await { it.entries.firstOrNull()?.calories == 150 }.entries[0]
        assertEquals(e.copy(name = "Latte, 12 fl oz").withServing(Serving(150)), changed)
        assertFalse(v.updateEntry(changed, "Latte", "abc", "", ""))
        assertFalse(v.updateEntry(changed, "  ", "100", "", ""))
        assertFalse(v.updateEntry(changed, "Latte", "20001", "", ""))
        assertFalse(v.updateEntry(changed, "Latte", "-1", "", ""))
        assertEquals(changed, v.await { true }.entries[0])
    }

    @Test fun editServing() = runTest {
        val e = repo.addEntries(dec12, listOf(NewEntry("Dumplings", Serving(500, 4.0, 5.0))), EntrySource.MANUAL)[0]
        val v = vm()
        v.await { it.total == 625 }
        assertTrue(v.updateEntry(e, "Dumplings", "500", "4", "6"))
        val changed = v.await { it.total == 750 }.entries.single()
        assertEquals(e.withServing(Serving(500, 4.0, 6.0)), changed)
        assertFalse(v.updateEntry(changed, "Dumplings", "500", "0", "6"))
        assertEquals(changed, v.await { true }.entries.single())
    }

    @Test fun cannotGoPastToday() = runTest {
        val v = vm()
        assertFalse(v.await { true }.canGoNext)
        v.nextDay()
        assertEquals(dec12, v.await { true }.date)
        v.previousDay()
        val s = v.await { it.date == dec11 }
        assertTrue(s.canGoNext)
        assertFalse(s.isToday)
        v.nextDay()
        assertEquals(dec12, v.await { it.date == dec12 }.date)
    }

    @Test fun todayAdvancesAfterMidnight() = runTest {
        val onToday = vm(dec12)
        val onOld = vm(dec10)
        onToday.await { it.date == dec12 }
        onOld.await { it.date == dec10 }
        now = dec13
        onToday.onResume()
        onOld.onResume()
        val s = onToday.await { it.date == dec13 }
        assertEquals(DayState.EMPTY_TODAY, s.state)
        assertTrue(s.isToday)
        assertEquals(dec10, onOld.await { true }.date)
        assertEquals(DayState.MISSING, onOld.await { it.state == DayState.MISSING }.state)
    }

    private suspend fun DayViewModel.awaitCalendar(p: (CalendarUiState) -> Boolean): CalendarUiState =
        withContext(Dispatchers.Default) { withTimeout(10_000) { calendar.first { it != null && p(it) }!! } }

    @Test fun calendarShowsMonthOfCurrentDay() = runTest {
        repo.addEntries(dec10, listOf(NewEntry("Toast", 100)), EntrySource.MANUAL)
        val v = vm()
        assertNull(v.calendar.value)
        v.openCalendar()
        val c = v.awaitCalendar { true }
        assertEquals(YearMonth.of(2026, 12), c.month)
        assertEquals(31, c.days.size)
        val marks = c.days.associate { it.date to it.mark }
        assertEquals(CalendarMark.NONE, marks[dec10.minusDays(1)])
        assertEquals(CalendarMark.LOGGED, marks[dec10])
        assertEquals(CalendarMark.NOT_LOGGED, marks[dec11])
        assertEquals(CalendarMark.NONE, marks[dec12])
        assertEquals(dec12, c.selected)
        assertEquals(dec12, c.today)
        assertFalse(c.canGoNext)
        v.closeCalendar()
        withContext(Dispatchers.Default) { withTimeout(10_000) { v.calendar.first { it == null } } }
    }

    @Test fun fastDayCountsAsFirstUse() = runTest {
        repo.markFast(dec10)
        val v = vm()
        v.openCalendar()
        val marks = v.awaitCalendar { true }.days.associate { it.date to it.mark }
        assertEquals(CalendarMark.FAST, marks[dec10])
        assertEquals(CalendarMark.NOT_LOGGED, marks[dec11])
    }

    @Test fun calendarMovesByMonthButNotPastToday() = runTest {
        val v = vm()
        v.openCalendar()
        v.nextMonth()
        assertEquals(YearMonth.of(2026, 12), v.awaitCalendar { true }.month)
        v.previousMonth()
        assertTrue(v.awaitCalendar { it.month == YearMonth.of(2026, 11) }.canGoNext)
        v.nextMonth()
        v.awaitCalendar { it.month == YearMonth.of(2026, 12) }
    }

    @Test fun pickingADateOpensItAndClosesCalendar() = runTest {
        val v = vm()
        v.openCalendar()
        v.awaitCalendar { true }
        v.pickDate(dec13) // tomorrow
        assertEquals(dec12, v.await { true }.date)
        assertNotNull(v.calendar.value)
        v.pickDate(dec10)
        assertEquals(dec10, v.await { it.date == dec10 }.date)
        withContext(Dispatchers.Default) { withTimeout(10_000) { v.calendar.first { it == null } } }
    }

    private val DayUiState.folder get() = items.filterIsInstance<DayItem.Folder>().firstOrNull()

    private suspend fun DayViewModel.message(): FolderMessage =
        withContext(Dispatchers.Default) { withTimeout(10_000) { folderMessages.first() } }

    @Test fun folderMessagesAndUndo() = runTest {
        val (a, b, c) = repo.addEntries(dec12, listOf(NewEntry("A", 1), NewEntry("B", 2), NewEntry("C", 4)), EntrySource.MANUAL)
        val v = vm()
        v.await { it.entries.size == 3 }
        v.createFolder("Dinner", listOf(a, b))
        assertEquals("Folder created", v.message().text)
        val folder = v.await { it.folder?.total == 3 }.folder!!.folder
        assertEquals(setOf(folder.id), v.openFolders.value) // starts open

        v.moveToFolder(c, folder.id)
        val moved = v.message()
        assertEquals("Moved to Dinner", moved.text)
        v.await { it.folder?.total == 7 }
        v.undoFolderChange(moved.change)
        v.await { it.folder?.total == 3 }

        v.moveToFolder(v.state.value.entries[0], null)
        assertEquals("Removed from Dinner", v.message().text)
        v.await { it.folder?.total == 2 }

        v.renameFolder(folder.id, "Lunch")
        v.await { it.folder?.folder?.name == "Lunch" }
        v.ungroup(folder.id)
        val ungrouped = v.message()
        assertEquals("Folder ungrouped", ungrouped.text)
        v.await { it.folder == null }
        v.undoFolderChange(ungrouped.change)
        assertEquals("Lunch", v.await { it.folder != null }.folder!!.folder.name)
    }

    @Test fun noMessageWhenNothingChanged() = runTest {
        val a = repo.addEntries(dec12, listOf(NewEntry("A", 1)), EntrySource.MANUAL).single()
        val v = vm()
        v.await { it.entries.size == 1 }
        v.moveToFolder(a, null)
        v.ungroup(99)
        assertNull(withContext(Dispatchers.Default) { withTimeoutOrNull(500) { v.folderMessages.first() } })
    }

    private val DayUiState.names get() = items.map {
        when (it) {
            is DayItem.Food -> it.entry.name
            is DayItem.Folder -> it.folder.name + it.entries.map { e -> e.name }
        }
    }

    @Test fun plainMoveSendsNoMessage() = runTest {
        val (_, _, c) = repo.addEntries(dec12, listOf(NewEntry("A", 1), NewEntry("B", 2), NewEntry("C", 4)), EntrySource.MANUAL)
        val v = vm()
        v.await { it.entries.size == 3 }
        v.move(ItemRef.Food(c.id), InsertPoint(null, 0))
        assertEquals(listOf("C", "A", "B"), v.await { it.names.first() == "C" }.names)
        assertNull(withContext(Dispatchers.Default) { withTimeoutOrNull(500) { v.folderMessages.first() } })
        v.moveBy(ItemRef.Food(c.id), 1)
        assertEquals(listOf("A", "C", "B"), v.await { it.names.first() == "A" }.names)
        v.moveBy(ItemRef.Food(c.id), 5) // past the end: still within its list
        assertEquals(listOf("A", "B", "C"), v.await { it.names.last() == "C" }.names)
        assertNull(withContext(Dispatchers.Default) { withTimeoutOrNull(500) { v.folderMessages.first() } })
    }

    @Test fun moveAcrossFolderSendsUndoMessage() = runTest {
        val (a, b, c) = repo.addEntries(dec12, listOf(NewEntry("A", 1), NewEntry("B", 2), NewEntry("C", 4)), EntrySource.MANUAL)
        val v = vm()
        v.await { it.entries.size == 3 }
        v.createFolder("Dinner", listOf(a, b))
        v.message()
        val folder = v.await { it.folder?.total == 3 }.folder!!.folder
        v.move(ItemRef.Food(c.id), InsertPoint(folder.id, 1))
        val moved = v.message()
        assertEquals("Moved to Dinner", moved.text)
        assertEquals(listOf("A", "C", "B"), v.await { it.folder?.total == 7 }.folder!!.entries.map { it.name })
        v.undoFolderChange(moved.change)
        assertEquals(listOf("Dinner[A, B]", "C"), v.await { it.folder?.total == 3 }.names)

        v.move(ItemRef.Food(a.id), InsertPoint(null, 0))
        assertEquals("Removed from Dinner", v.message().text)
        assertEquals(listOf("A", "Dinner[B]", "C"), v.await { it.folder?.total == 2 }.names)
    }

    @Test fun sortAppliesOrderAndUndoRestores() = runTest {
        repo.addEntries(dec12, listOf(NewEntry("A", 100), NewEntry("B", 300), NewEntry("C", 200)), EntrySource.MANUAL)
        val v = vm()
        v.await { it.entries.size == 3 }
        v.sort(app.caloriecount.domain.SortBy.CALORIES)
        val m = withContext(Dispatchers.Default) { withTimeout(10_000) { v.orderMessages.first() } }
        assertEquals("Sorted by calories", m.text)
        assertEquals(listOf("B", "C", "A"), v.await { it.names == listOf("B", "C", "A") }.names)
        v.undoSort(m.before, m.date)
        assertEquals(listOf("A", "B", "C"), v.await { it.names == listOf("A", "B", "C") }.names)
    }

    @Test fun undoSortAfterChangingDayRestoresSortedDay() = runTest {
        repo.addEntries(dec12, listOf(NewEntry("A", 100), NewEntry("B", 300)), EntrySource.MANUAL)
        repo.addEntries(dec11, listOf(NewEntry("X", 100), NewEntry("Y", 300)), EntrySource.MANUAL)
        val v = vm()
        v.await { it.entries.size == 2 }
        v.sort(app.caloriecount.domain.SortBy.CALORIES)
        val m = withContext(Dispatchers.Default) { withTimeout(10_000) { v.orderMessages.first() } }
        v.await { it.names == listOf("B", "A") }
        v.previousDay()
        v.await { it.date == dec11 && it.names == listOf("X", "Y") }
        v.undoSort(m.before, m.date)
        v.nextDay()
        v.await { it.date == dec12 && it.names == listOf("A", "B") }
        v.previousDay()
        assertEquals(listOf("X", "Y"), v.await { it.date == dec11 && it.entries.size == 2 }.names)
    }

    @Test fun openFoldersSurviveANewViewModel() = runTest {
        val first = vm()
        first.toggleFolder(7)
        assertEquals(setOf(7L), vm().openFolders.value)
        first.toggleFolder(7)
        assertEquals(emptySet<Long>(), vm().openFolders.value)
    }

    @Test fun showTodayLeavesAPastDay() = runTest {
        repo.markFast(dec11)
        val v = vm(dec11)
        v.await { it.state == DayState.FAST }
        assertFalse(v.requestAddFood())
        v.await { it.confirmAddOnFastDay }
        v.showToday()
        val s = v.await { it.date == dec12 }
        assertTrue(s.isToday)
        assertFalse(s.canGoNext)
        assertFalse(s.confirmAddOnFastDay)
    }

    @Test fun showTodayAfterMidnight() = runTest {
        val v = vm()
        v.previousDay()
        v.await { it.date == dec11 }
        now = dec13
        v.showToday()
        val s = v.await { it.date == dec13 && it.today == dec13 }
        assertTrue(s.isToday)
    }
}
