package app.caloriecount.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Sex
import app.caloriecount.domain.Today
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class BodyRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsStore
    private lateinit var weights: WeightRepository
    private lateinit var body: BodyRepository
    private val date = LocalDate.of(2026, 12, 26)
    private val today = MutableStateFlow(date)
    private val details = BodyDetails(66, LocalDate.of(1995, 3, 4), Sex.MALE, ActivityLevel.LIGHT, Pace.ONE)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        settings = SettingsStore(PreferenceDataStoreFactory.create { File(tmp.root, "s.preferences_pb") })
        weights = WeightRepository(db)
        body = BodyRepository(settings, weights)
    }

    @After fun tearDown() { db.close() }

    private suspend fun suggested() = body.observe(today).first().numbers?.suggestion?.calories

    @Test fun noDetailsMeansNoNumbers() = runTest {
        weights.add(date, 400, 169.3)
        assertEquals(BodyState(null, 169.3, null), body.observe(today).first())
    }

    @Test fun noWeighInMeansNoNumbers() = runTest {
        settings.setBodyDetails(details)
        assertEquals(BodyState(details, null, null), body.observe(today).first())
    }

    @Test fun followsTheLatestWeighInButLeavesTheGoal() = runTest {
        val goals = GoalRepository(db, Today { date })
        goals.setGoal(1900)
        settings.setBodyDetails(details)
        weights.add(date.minusDays(1), 400, 169.3)
        assertEquals(1790, suggested())
        val latest = weights.add(date, 400, 160.0)
        assertEquals(1732, suggested())
        weights.updateWeight(latest.id, 169.3)
        assertEquals(1790, suggested())
        weights.updateWeight(latest.id, 160.0)
        weights.delete(latest.id)
        assertEquals(1790, suggested())
        assertEquals(1900, goals.observeCurrentGoal().first())
    }

    @Test fun usesTheGoalWeight() = runTest {
        settings.setBodyDetails(details)
        settings.setGoalWeight(170.0)
        weights.add(date, 400, 169.3)
        assertEquals(2290, suggested())
    }

    @Test fun usesTheGivenDate() = runTest {
        settings.setBodyDetails(details)
        weights.add(date, 400, 169.3)
        assertEquals(1666, body.observe(today).first().numbers?.bmr)
        today.value = LocalDate.of(2027, 3, 4)
        assertEquals(1661, body.observe(today).first().numbers?.bmr)
        today.value = LocalDate.of(2076, 3, 4)
        assertNull(body.observe(today).first().numbers)
    }
}
