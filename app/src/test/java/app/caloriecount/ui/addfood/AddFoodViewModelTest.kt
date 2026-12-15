package app.caloriecount.ui.addfood

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.DayRepository
import app.caloriecount.data.FolderRepository
import app.caloriecount.data.NewEntry
import app.caloriecount.data.SuggestionAdd
import app.caloriecount.data.SuggestionRepository
import app.caloriecount.data.TagRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.serving
import app.caloriecount.domain.Serving
import app.caloriecount.domain.Suggestion
import app.caloriecount.domain.Today
import app.caloriecount.llm.CalorieEstimator
import app.caloriecount.llm.EstimateError
import app.caloriecount.llm.EstimateResult
import app.caloriecount.llm.EstimatedItem
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

private class FakeEstimator(var result: EstimateResult) : CalorieEstimator {
    var lastTags: List<String>? = null
    override suspend fun estimate(description: String, tags: List<String>): EstimateResult { lastTags = tags; return result }
    override suspend fun reestimate(current: List<EstimatedItem>, correction: String, tags: List<String>) = result
}

private class CountingSuggestions(db: AppDatabase, today: Today) : SuggestionRepository(db, today) {
    val queries = mutableListOf<String>()
    val started = java.util.concurrent.atomic.AtomicInteger()
    val finished = java.util.concurrent.atomic.AtomicInteger()

    override suspend fun suggest(query: String): List<Suggestion> {
        queries += query
        started.incrementAndGet()
        try { return super.suggest(query) } finally { finished.incrementAndGet() }
    }

    override suspend fun quickAdd(): List<Suggestion> {
        started.incrementAndGet()
        try { return super.quickAdd() } finally { finished.incrementAndGet() }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AddFoodViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var days: DayRepository
    private lateinit var suggestions: CountingSuggestions
    private val date = LocalDate.of(2026, 12, 12)
    private val today = Today { date }

    @Before fun setUp() {
        main = StandardTestDispatcher()
        Dispatchers.setMain(main)
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        days = DayRepository(db, today)
        suggestions = CountingSuggestions(db, today)
    }

    @After fun tearDown() {
        // Cancel first so no new query can start, then let the running ones finish while the test Main is still set.
        created.forEach { it.viewModelScope.cancel() }
        val deadline = System.currentTimeMillis() + 5_000
        do {
            main.scheduler.advanceUntilIdle()
            Thread.sleep(50)
        } while (suggestions.started.get() != suggestions.finished.get() && System.currentTimeMillis() < deadline)
        main.scheduler.advanceUntilIdle()
        assertEquals("queries still running", suggestions.started.get(), suggestions.finished.get())
        db.close()
        Dispatchers.resetMain()
    }

    private lateinit var main: kotlinx.coroutines.test.TestDispatcher
    private val created = mutableListOf<AddFoodViewModel>()

    private fun vm(est: CalorieEstimator = FakeEstimator(EstimateResult.Success(emptyList())), folderId: Long? = null) =
        AddFoodViewModel(date, days, suggestions, est, TagRepository(db), folderId).also { created += it }

    /** Runs the test dispatcher and waits (real time) for Room's executors until [p] holds. */
    private fun TestScope.settle(v: AddFoodViewModel, p: (AddFoodUiState) -> Boolean): AddFoodUiState {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            if (p(v.state.value)) return v.state.value
            Thread.sleep(10)
        }
        fail("condition not reached, state=${v.state.value}")
        throw AssertionError()
    }

    private suspend fun entries() = days.observeDay(date).first().entries

    private val pizzaLatte = EstimateResult.Success(listOf(EstimatedItem("Pizza", 570), EstimatedItem("Latte", 190)))

    @Test fun estimateThenEditThenSave() = runTest {
        val v = vm(FakeEstimator(pizzaLatte))
        v.onTextChange("pizza and latte")
        v.estimate()
        val s = settle(v) { it.mode is AddFoodMode.Review }
        assertEquals(listOf(ReviewItem("Pizza", "570"), ReviewItem("Latte", "190")), (s.mode as AddFoodMode.Review).items)
        v.editItem(1, ReviewItem("Latte", "220"))
        assertTrue(v.state.value.canSave)
        v.save()
        settle(v) { it.mode == AddFoodMode.Saved }
        val e = entries()
        assertEquals(listOf(570, 220), e.map { it.calories })
        assertTrue(e.all { it.source == EntrySource.LLM })
    }

    @Test fun nothingSavedBeforeSave() = runTest {
        val v = vm(FakeEstimator(pizzaLatte))
        v.onTextChange("pizza and latte")
        v.estimate()
        settle(v) { it.mode is AddFoodMode.Review }
        assertTrue(entries().isEmpty())
    }

    @Test fun networkErrorKeepsText() = runTest {
        val v = vm(FakeEstimator(EstimateResult.Failure(EstimateError.NETWORK)))
        v.onTextChange("pizza")
        v.estimate()
        val s = settle(v) { it.error != null }
        assertEquals("Couldn't reach the AI service. Check your connection or enter calories yourself.", s.error)
        assertEquals("pizza", s.text)
        assertEquals(AddFoodMode.Input, s.mode)
    }

    @Test fun failedEstimateShowsManualField() = runTest {
        val v = vm(FakeEstimator(EstimateResult.Failure(EstimateError.NETWORK)))
        v.onTextChange("pizza")
        assertFalse(v.state.value.showManual)
        v.estimate()
        val s = settle(v) { it.error != null }
        assertTrue(s.showManual)
        v.reset()
        assertFalse(v.state.value.showManual)
    }

    @Test fun invalidReviewBlocksSave() = runTest {
        val v = vm(FakeEstimator(pizzaLatte))
        v.onTextChange("pizza and latte")
        v.estimate()
        settle(v) { it.mode is AddFoodMode.Review }
        v.editItem(0, ReviewItem("Pizza", "abc"))
        assertFalse(v.state.value.canSave)
    }

    @Test fun manualSave() = runTest {
        val v = vm()
        v.onTextChange("Banana")
        assertFalse(v.state.value.canSave)
        v.onManualCaloriesChange("105")
        assertTrue(v.state.value.canSave)
        v.save()
        settle(v) { it.mode == AddFoodMode.Saved }
        val e = entries()
        assertEquals(1, e.size)
        assertEquals("Banana", e[0].name)
        assertEquals(105, e[0].calories)
        assertEquals(EntrySource.MANUAL, e[0].source)
    }

    @Test fun suggestionsDebounced() = runTest {
        val v = vm()
        runCurrent()
        v.onTextChange("la")
        advanceTimeBy(100)
        v.onTextChange("lat")
        advanceTimeBy(150)
        runCurrent()
        assertEquals(listOf("lat"), suggestions.queries)
    }

    @Test fun addSuggestionAddsImmediately() = runTest {
        val v = vm()
        v.addSuggestion(Suggestion("Oatmeal", Serving(300), 3, date))
        settle(v) { it.mode == AddFoodMode.Saved }
        val e = entries()
        assertEquals(listOf("Oatmeal"), e.map { it.name })
        assertEquals(EntrySource.MANUAL, e[0].source)
        assertEquals(SuggestionAdd(e.single(), null), v.lastAdded.value)
    }

    @Test fun reopenStartsFresh() = runTest {
        val v = vm()
        v.addSuggestion(Suggestion("Oatmeal", Serving(300), 3, date))
        settle(v) { it.mode == AddFoodMode.Saved }
        assertNotNull(v.lastAdded.value)
        v.reset()
        val s = settle(v) { true }
        assertEquals(AddFoodMode.Input, s.mode)
        assertEquals("", s.text)
        assertEquals("", s.manualCalories)
        assertNull(s.error)
        assertNull(v.lastAdded.value)
    }

    @Test fun doubleSaveInsertsOnce() = runTest {
        val v = vm()
        v.onTextChange("Banana")
        v.onManualCaloriesChange("105")
        v.save()
        v.save()
        settle(v) { it.mode == AddFoodMode.Saved }
        advanceUntilIdle()
        assertEquals(1, entries().size)
    }

    @Test fun addSuggestionIgnoredOutsideInput() = runTest {
        val v = vm(FakeEstimator(pizzaLatte))
        v.onTextChange("pizza")
        v.estimate()
        settle(v) { it.mode is AddFoodMode.Review }
        v.addSuggestion(Suggestion("Oatmeal", Serving(300), 3, date))
        advanceUntilIdle() // addSuggestion is a synchronous no-op here: nothing was launched
        assertTrue(entries().isEmpty())
    }

    @Test fun resetDuringSaveStaysFresh() = runTest {
        val v = vm()
        v.onTextChange("Banana")
        v.onManualCaloriesChange("105")
        v.save()
        v.reset() // sheet closed before the (not yet started) save coroutine ran
        val deadline = System.currentTimeMillis() + 10_000
        while (entries().isEmpty() && System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            Thread.sleep(10)
        }
        repeat(5) { advanceUntilIdle(); Thread.sleep(10) }
        assertEquals(1, entries().size)
        val s = v.state.value
        assertEquals(AddFoodMode.Input, s.mode)
        assertEquals("", s.text)
        assertEquals("", s.manualCalories)
        assertNull(v.lastAdded.value)
    }

    @Test fun resetDuringSuggestionAddKeepsLastAddedEmpty() = runTest {
        val v = vm()
        v.addSuggestion(Suggestion("Oatmeal", Serving(300), 3, date))
        v.reset()
        val deadline = System.currentTimeMillis() + 10_000
        while (entries().isEmpty() && System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            Thread.sleep(10)
        }
        repeat(5) { advanceUntilIdle(); Thread.sleep(10) }
        assertEquals(1, entries().size)
        assertEquals(AddFoodMode.Input, v.state.value.mode)
        assertNull(v.lastAdded.value)
    }

    @Test fun manualServingSavesTotal() = runTest {
        val v = vm()
        v.onTextChange("Dumplings")
        v.onManualCaloriesChange("500")
        v.onManualPerChange("4")
        v.onManualAmountChange("5")
        v.save()
        settle(v) { it.mode == AddFoodMode.Saved }
        val e = entries().single()
        assertEquals(625, e.calories)
        assertEquals(Serving(500, 4.0, 5.0), e.serving)
    }

    @Test fun blankPerAndAmountMeanOne() = runTest {
        val v = vm()
        v.onTextChange("Sandwich")
        v.onManualCaloriesChange("300")
        v.save()
        settle(v) { it.mode == AddFoodMode.Saved }
        assertEquals(Serving(300), entries().single().serving)
    }

    @Test fun badAmountBlocksSave() = runTest {
        val v = vm()
        v.onTextChange("Sandwich")
        v.onManualCaloriesChange("300")
        assertTrue(v.state.value.canSave)
        v.onManualAmountChange("0")
        assertFalse(v.state.value.canSave)
        v.onManualAmountChange("2")
        assertTrue(v.state.value.canSave)
        v.onManualPerChange("1,5")
        assertFalse(v.state.value.canSave)
    }

    @Test fun editSuggestionFillsAllFieldsAndResetClearsThem() = runTest {
        val v = vm()
        v.editSuggestion(Suggestion("Dumplings", Serving(500, 4.0, 5.0), 1, date))
        val s = v.state.value
        assertEquals(listOf("Dumplings", "500", "4", "5"), listOf(s.text, s.manualCalories, s.manualPer, s.manualAmount))
        assertTrue(s.showManual)
        v.editSuggestion(Suggestion("Coffee", Serving(5), 1, date))
        assertEquals(listOf("5", "", ""), v.state.value.run { listOf(manualCalories, manualPer, manualAmount) })
        v.editSuggestion(Suggestion("Dumplings", Serving(500, 4.0, 5.0), 1, date))
        v.reset()
        assertEquals(listOf("", "", "", ""), v.state.value.run { listOf(text, manualCalories, manualPer, manualAmount) })
    }

    @Test fun reviewShowsAmounts() = runTest {
        val reply = listOf(EstimatedItem("Pepperoni pizza, slice", Serving(570, 2.0, 2.0)), EstimatedItem("Latte, 16 fl oz", 190))
        val v = vm(FakeEstimator(EstimateResult.Success(reply)))
        v.onTextChange("2 slices of pepperoni pizza and a latte")
        v.estimate()
        val s = settle(v) { it.mode is AddFoodMode.Review }
        assertEquals(
            listOf(ReviewItem("Pepperoni pizza, slice", "570", "2", "2"), ReviewItem("Latte, 16 fl oz", "190")),
            (s.mode as AddFoodMode.Review).items,
        )
        v.save()
        settle(v) { it.mode == AddFoodMode.Saved }
        assertEquals(listOf(570, 190), entries().map { it.calories })
        assertEquals(Serving(570, 2.0, 2.0), entries()[0].serving)
    }

    @Test fun everythingGoesIntoTheFolder() = runTest {
        val ribeye = days.addEntries(date, listOf(NewEntry("Ribeye", 850)), EntrySource.MANUAL).single()
        val folder = FolderRepository(db).create("Dinner", listOf(ribeye.id))!!.first
        val v = vm(FakeEstimator(pizzaLatte), folder.id)
        v.onTextChange("Banana")
        v.onManualCaloriesChange("105")
        v.save()
        settle(v) { it.mode == AddFoodMode.Saved }
        v.reset()
        v.onTextChange("pizza and latte")
        v.estimate()
        settle(v) { it.mode is AddFoodMode.Review }
        v.save()
        settle(v) { it.mode == AddFoodMode.Saved }
        v.reset()
        v.addSuggestion(Suggestion("Oatmeal", Serving(300), 3, date))
        settle(v) { it.mode == AddFoodMode.Saved }
        val e = entries()
        assertEquals(listOf("Ribeye", "Banana", "Pizza", "Latte", "Oatmeal"), e.map { it.name })
        assertTrue(e.all { it.folderId == folder.id })
    }

    private suspend fun seedTagged(): Pair<Long, Long> {
        val tags = TagRepository(db)
        tags.add("\uD83E\uDD64", "Drink")
        tags.add("\u2615", "Coffee")
        val (drink, coffee) = tags.observeAll().first().map { it.id }
        days.addEntries(LocalDate.of(2026, 12, 10), listOf(NewEntry("Latte", Serving(190), drink)), EntrySource.MANUAL)
        return drink to coffee
    }

    @Test fun manualFieldsPickUpRememberedTag() = runTest {
        val (drink, _) = seedTagged()
        val v = vm()
        v.onTextChange("Latte")
        val s = settle(v) { it.manualTagId != null }
        assertEquals(drink, s.manualTagId)
        assertEquals(2, s.tags.size)
        v.onManualCaloriesChange("190")
        v.save()
        settle(v) { it.mode == AddFoodMode.Saved }
        assertEquals(drink, entries().single().tagId)
    }

    @Test fun ownersPickIsNotOverwritten() = runTest {
        val (_, coffee) = seedTagged()
        val v = vm()
        v.onManualTagChange(coffee)
        v.onTextChange("Latte")
        settle(v) { suggestions.finished.get() >= 2 }
        advanceUntilIdle()
        assertEquals(coffee, v.state.value.manualTagId)
        v.onManualTagChange(null) // picking None is also a pick
        v.onTextChange("Latte ")
        settle(v) { suggestions.finished.get() >= 3 }
        assertNull(v.state.value.manualTagId)
    }

    @Test fun suggestionAddKeepsItsTag() = runTest {
        val (drink, _) = seedTagged()
        val v = vm()
        val sug = suggestions.suggest("Latte").single()
        assertEquals(drink, sug.tagId)
        v.addSuggestion(sug)
        settle(v) { it.mode == AddFoodMode.Saved }
        assertEquals(drink, entries().single().tagId)
    }

    @Test fun reviewItemsStartWithRememberedTag() = runTest {
        val (drink, _) = seedTagged()
        val v = vm(FakeEstimator(EstimateResult.Success(listOf(EstimatedItem("Latte", 190), EstimatedItem("Toast", 80)))))
        v.onTextChange("latte and toast")
        v.estimate()
        val items = (settle(v) { it.mode is AddFoodMode.Review }.mode as AddFoodMode.Review).items
        assertEquals(listOf<Long?>(drink, null), items.map { it.tagId })
    }

    @Test fun rememberedTagBeatsAiGuess() = runTest {
        val (drink, coffee) = seedTagged()
        val est = FakeEstimator(
            EstimateResult.Success(
                listOf(EstimatedItem("Latte", Serving(190), "Coffee"), EstimatedItem("Espresso", Serving(5), "coffee"), EstimatedItem("Toast", Serving(80), "Dessert")),
            ),
        )
        val v = vm(est)
        v.onTextChange("latte espresso toast")
        v.estimate()
        val items = (settle(v) { it.mode is AddFoodMode.Review }.mode as AddFoodMode.Review).items
        assertEquals(listOf<Long?>(drink, coffee, null), items.map { it.tagId })
        assertEquals(listOf("Drink", "Coffee"), est.lastTags)
    }
}
