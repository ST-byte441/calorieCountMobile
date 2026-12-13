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
class GoalRepositoryTest {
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

    @Test fun setGoalTwiceSameDayKeepsOneRowForToday() = runTest {
        val g = GoalRepository(db, today)
        g.setGoal(1800)
        g.setGoal(1700)
        assertEquals(listOf(CalorieGoal(LocalDate.of(1970, 1, 1), 2000), CalorieGoal(dec12, 1700)), g.observeGoals().first())
        assertEquals(1700, g.observeCurrentGoal().first())
    }

    @Test fun setGoalOutOfRangeThrows() = runTest {
        try {
            GoalRepository(db, today).setGoal(100)
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {}
    }

    @Test fun pastDaysKeepTheirGoal() = runTest {
        db.goalDao().upsert(CalorieGoal(LocalDate.of(2026, 12, 1), 2000))
        GoalRepository(db, today).setGoal(1500)
        val week = DayRepository(db, today).observeSummaries(Period(dec7, LocalDate.of(2026, 12, 13))).first()
        assertEquals(2000, week.first { it.date == dec7 }.goal)
        assertEquals(1500, week.first { it.date == dec12 }.goal)
    }

    @Test fun firstGoalChangeKeepsEarlierDaysAtDefault() = runTest {
        val repo = DayRepository(db, today)
        for (d in 7..11) repo.addEntries(LocalDate.of(2026, 12, d), listOf(NewEntry("Food", 1500)), EntrySource.MANUAL)
        GoalRepository(db, today).setGoal(1800)
        val week = repo.observeSummaries(Period(dec7, LocalDate.of(2026, 12, 13))).first()
        for (d in 7..11) assertEquals(2000, week.first { it.date == LocalDate.of(2026, 12, d) }.goal)
        assertEquals(1800, week.first { it.date == dec12 }.goal)
    }
}
