package app.caloriecount.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.domain.DEFAULT_GROUPS
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DaoTest {
    private lateinit var db: AppDatabase

    private val dec10 = LocalDate.of(2026, 12, 10)
    private val dec11 = LocalDate.of(2026, 12, 11)
    private val dec12 = LocalDate.of(2026, 12, 12)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun entry(date: LocalDate, name: String, calories: Int) =
        FoodEntry(date = date, name = name, calories = calories, source = EntrySource.MANUAL, createdAt = Instant.ofEpochMilli(1000))

    @Test
    fun totalsBetweenSumsPerDate() = runTest {
        db.foodDao().insertAll(
            listOf(entry(dec10, "A", 350), entry(dec10, "B", 190), entry(dec11, "C", 820)),
        )
        assertEquals(
            listOf(DateTotal(dec10, 540, 2), DateTotal(dec11, 820, 1)),
            db.foodDao().observeTotalsBetween(dec10, dec11).first(),
        )
    }

    @Test
    fun twoWeighInsSameDateBothKept() = runTest {
        val a = db.weightDao().insert(WeightLog(date = dec12, minuteOfDay = 420, weightLb = 182.4))
        val b = db.weightDao().insert(WeightLog(date = dec12, minuteOfDay = null, weightLb = 181.9))
        assertEquals(
            listOf(
                WeightLog(b, dec12, null, 181.9),
                WeightLog(a, dec12, 420, 182.4),
            ),
            db.weightDao().all(),
        )
        assertEquals(2, db.weightDao().observeDay(dec12).first().size)
    }

    @Test
    fun goalUpsertSameDayReplaces() = runTest {
        db.goalDao().upsert(CalorieGoal(dec12, 2000))
        db.goalDao().upsert(CalorieGoal(dec12, 1800))
        assertEquals(listOf(CalorieGoal(dec12, 1800)), db.goalDao().all())
    }

    @Test
    fun ftsMatchesWordPrefix() = runTest {
        db.foodDao().insertAll(
            listOf(
                entry(dec12, "Latte, 16 fl oz", 190),
                entry(dec12, "Iced latte w/ oat milk", 150),
                entry(dec12, "Pepperoni pizza, 2 slices", 600),
            ),
        )
        assertEquals(
            setOf("Latte, 16 fl oz", "Iced latte w/ oat milk"),
            db.suggestionDao().matchingEntries("lat*").map { it.name }.toSet(),
        )
    }

    @Test
    fun ftsFollowsDeletes() = runTest {
        db.foodDao().insertAll(
            listOf(entry(dec12, "Latte, 16 fl oz", 190), entry(dec12, "Iced latte w/ oat milk", 150)),
        )
        val iced = db.foodDao().all().first { it.name.startsWith("Iced") }
        db.foodDao().delete(iced)
        assertEquals(
            listOf("Latte, 16 fl oz"),
            db.suggestionDao().matchingEntries("lat*").map { it.name },
        )
    }

    @Test
    fun freshDatabaseHasStarterTags() = runTest {
        // The in-memory builder in setUp has no callback; use the real builder path.
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fresh = buildDatabase(context)
        try {
            val tags = fresh.tagDao().all()
            val groups = fresh.tagDao().allGroups()
            assertEquals(DEFAULT_GROUPS.map { it.name }, groups.map { it.name })
            assertEquals(DEFAULT_GROUPS.flatMap { it.tags }, tags.map { it.emoji to it.name })
            assertEquals((0..29).toList(), tags.map { it.position })
            val names = groups.associate { it.id to it.name }
            assertEquals(DEFAULT_GROUPS.flatMap { g -> g.tags.map { g.name } }, tags.map { names[it.groupId] })
        } finally {
            fresh.close()
            context.deleteDatabase("calories.db")
        }
    }

    @Test
    fun clearTagUntagsOnlyThatTag() = runTest {
        val a = db.tagDao().insert(FoodTag(emoji = "A", name = "a", position = 0))
        val b = db.tagDao().insert(FoodTag(emoji = "B", name = "b", position = 1))
        db.foodDao().insertAll(
            listOf(entry(dec10, "x", 1).copy(tagId = a), entry(dec10, "y", 1).copy(tagId = b), entry(dec10, "z", 1)),
        )
        db.foodDao().clearTag(a)
        assertEquals(listOf(null, b, null), db.foodDao().all().map { it.tagId })
    }
}
