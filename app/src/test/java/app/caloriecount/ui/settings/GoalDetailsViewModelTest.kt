package app.caloriecount.ui.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.GoalRepository
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Sex
import app.caloriecount.domain.Today
import app.caloriecount.domain.goalFor
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class GoalDetailsViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var file: File
    private lateinit var store: SettingsStore
    private lateinit var weights: WeightRepository
    private lateinit var goals: GoalRepository
    private var date = LocalDate.of(2026, 12, 26)
    private val today = Today { date }
    private val created = mutableListOf<GoalDetailsViewModel>()
    private val details = BodyDetails(66, LocalDate.of(1995, 3, 4), Sex.MALE, ActivityLevel.LIGHT, Pace.ONE)

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        file = File.createTempFile("settings", ".preferences_pb").also { it.delete() }
        store = SettingsStore(PreferenceDataStoreFactory.create { file })
        weights = WeightRepository(db)
        goals = GoalRepository(db, today)
    }

    @After fun tearDown() {
        created.forEach { it.viewModelScope.cancel() }
        Thread.sleep(50)
        db.close()
        file.delete()
        Dispatchers.resetMain()
    }

    private suspend fun vm() = GoalDetailsViewModel(store, weights, goals, today).also { created += it; it.await { true } }

    private suspend fun GoalDetailsViewModel.await(p: (GoalDetailsUiState) -> Boolean): GoalDetailsUiState =
        withContext(Dispatchers.Default) { withTimeout(10_000) { state.first { it != null && p(it) }!! } }

    private suspend fun awaitSaved(d: BodyDetails) =
        withContext(Dispatchers.Default) { withTimeout(10_000) { store.settings.first { it.bodyDetails == d } } }

    /** Long enough for a write that shouldn't happen. */
    private suspend fun settle() = withContext(Dispatchers.Default) { delay(200) }

    private suspend fun saved() = store.settings.first().bodyDetails

    @Test fun startsEmpty() = runTest {
        val s = vm().await { true }
        assertEquals(listOf("", ""), listOf(s.feet, s.inches))
        assertEquals(listOf(null, null, null), listOf(s.birthday, s.sex, s.activity))
        assertEquals(Pace.ONE, s.pace)
        assertNull(s.numbers)
    }

    @Test fun savedDetailsFillTheFields() = runTest {
        store.setBodyDetails(details.copy(pace = Pace.HALF))
        val s = vm().await { true }
        assertEquals(listOf("5", "6"), listOf(s.feet, s.inches))
        assertEquals(details.birthday, s.birthday)
        assertEquals(31, s.age)
        assertEquals(Sex.MALE, s.sex)
        assertEquals(ActivityLevel.LIGHT, s.activity)
        assertEquals(Pace.HALF, s.pace)
    }

    @Test fun savesOnceEverythingIsValid() = runTest {
        weights.add(date, 400, 169.3)
        val vm = vm()
        vm.setFeet("5"); vm.setInches("6"); vm.setBirthday(details.birthday); vm.setSex(Sex.MALE)
        settle()
        assertNull(saved())
        vm.setActivity(ActivityLevel.LIGHT)
        awaitSaved(details)
        assertEquals(1790, vm.await { it.numbers != null }.numbers?.suggestion?.calories)
        vm.setPace(Pace.HALF)
        awaitSaved(details.copy(pace = Pace.HALF))
        assertEquals(2000, goals.observeCurrentGoal().first())
    }

    @Test fun clearingAFieldKeepsTheSavedDetails() = runTest {
        store.setBodyDetails(details)
        weights.add(date, 400, 169.3)
        val vm = vm()
        vm.await { it.numbers != null }
        vm.setFeet("")
        val s = vm.await { it.feet == "" }
        assertNull(s.numbers)
        assertNull(s.heightError)
        settle()
        assertEquals(details, saved())
        assertEquals("5", vm().await { true }.feet)
    }

    @Test fun heightLimits() = runTest {
        val vm = vm()
        for ((ft, inches) in listOf("3" to "11", "8" to "0", "5" to "12", "x" to "1")) {
            vm.setFeet(ft); vm.setInches(inches)
            val s = vm.await { it.feet == ft && it.inches == inches }
            assertEquals("$ft $inches", "Enter a height from 4 ft 0 in to 7 ft 11 in.", s.heightError)
        }
        for ((ft, inches) in listOf("4" to "0", "7" to "11")) {
            vm.setFeet(ft); vm.setInches(inches)
            assertNull(vm.await { it.feet == ft && it.inches == inches }.heightError)
        }
    }

    @Test fun ageLimitsAreShownAndNotSaved() = runTest {
        val vm = vm()
        vm.setFeet("5"); vm.setInches("6"); vm.setSex(Sex.MALE); vm.setActivity(ActivityLevel.LIGHT)
        for (age in listOf(19L, 81L)) {
            val birthday = date.minusYears(age)
            vm.setBirthday(birthday)
            assertEquals(AGE_LIMIT_TEXT, vm.await { it.birthday == birthday }.birthdayError)
        }
        settle()
        assertNull(saved())
        vm.setBirthday(details.birthday)
        assertNull(vm.await { it.birthday == details.birthday }.birthdayError)
    }

    @Test fun useSuggestionChangesOnlyTodayOnwards() = runTest {
        store.setBodyDetails(details)
        weights.add(date, 400, 169.3)
        val vm = vm()
        vm.await { it.numbers != null }
        vm.useSuggestion()
        vm.await { it.currentGoal == 1790 }
        assertEquals(2000, goalFor(date.minusDays(1), goals.observeGoals().first()))
    }

    @Test fun useSuggestionWithoutOneDoesNothing() = runTest {
        val vm = vm()
        vm.useSuggestion()
        val noCut = BodyDetails(60, LocalDate.of(1950, 1, 1), Sex.FEMALE, ActivityLevel.SEDENTARY, Pace.ONE)
        store.setBodyDetails(noCut)
        weights.add(date, 400, 100.0)
        val vm2 = vm()
        assertNull(vm2.await { it.numbers != null }.numbers!!.suggestion.calories)
        vm2.useSuggestion()
        settle()
        assertEquals(emptyList<Any>(), goals.observeGoals().first())
    }

    @Test fun birthdayCountsAfterResume() = runTest {
        store.setBodyDetails(details)
        date = LocalDate.of(2027, 3, 3)
        val vm = vm()
        assertEquals(31, vm.await { true }.age)
        date = date.plusDays(1)
        vm.onResume()
        assertEquals(32, vm.await { it.age != 31 }.age)
    }
}
