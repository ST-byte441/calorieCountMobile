package app.caloriecount.data

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FastDay
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.CalendarDay
import app.caloriecount.domain.DaySummary
import app.caloriecount.domain.DayState
import app.caloriecount.domain.Period
import app.caloriecount.domain.Today
import app.caloriecount.domain.buildDaySummaries
import app.caloriecount.domain.calendarDays
import app.caloriecount.domain.dayState
import app.caloriecount.domain.goalFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class NewEntry(val name: String, val calories: Int)

data class DayView(
    val date: LocalDate,
    val state: DayState,
    val entries: List<FoodEntry>,
    val total: Int,
    val goal: Int,
) {
    val isOver: Boolean get() = state == DayState.LOGGED && total > goal
}

class DayRepository(
    private val db: AppDatabase,
    private val today: Today,
    private val clock: () -> Instant = Instant::now,
) {
    private val foodDao = db.foodDao()
    private val fastDao = db.fastDayDao()
    private val goalDao = db.goalDao()

    fun observeDay(date: LocalDate): Flow<DayView> =
        combine(foodDao.observeForDate(date), fastDao.observeIsFast(date), goalDao.observeAll()) { entries, fast, goals ->
            DayView(
                date = date,
                state = dayState(date, entries.size, fast, today.date()),
                entries = entries,
                total = entries.sumOf { it.calories },
                goal = goalFor(date, goals),
            )
        }

    fun observeSummaries(period: Period): Flow<List<DaySummary>> =
        combine(
            foodDao.observeTotalsBetween(period.start, period.end),
            fastDao.observeBetween(period.start, period.end),
            goalDao.observeAll(),
        ) { totals, fasts, goals ->
            buildDaySummaries(period, totals, fasts.map { it.date }.toSet(), goals, today.date())
        }

    fun observeCalendar(month: YearMonth): Flow<List<CalendarDay>> {
        val firstUsed = combine(foodDao.observeFirstDate(), fastDao.observeFirstDate()) { food, fast ->
            listOfNotNull(food, fast).minOrNull()
        }
        return combine(observeSummaries(Period(month.atDay(1), month.atEndOfMonth())), firstUsed, ::calendarDays)
    }

    suspend fun isFast(date: LocalDate): Boolean = fastDao.isFast(date)

    /** Returns the inserted rows with their generated ids. */
    suspend fun addEntries(date: LocalDate, items: List<NewEntry>, source: EntrySource): List<FoodEntry> {
        val cleaned = items.map { NewEntry(it.name.trim(), it.calories) }
        require(cleaned.all { it.name.isNotEmpty() }) { "Entry name must not be blank" }
        require(cleaned.all { it.calories in 0..20000 }) { "Calories must be in 0..20000" }
        if (cleaned.isEmpty()) return emptyList()
        return db.withTransaction {
            fastDao.delete(date)
            val now = clock().truncatedTo(ChronoUnit.MILLIS) // DB stores epoch millis
            val rows = cleaned.map {
                FoodEntry(date = date, name = it.name, calories = it.calories, source = source, createdAt = now)
            }
            val ids = foodDao.insertAll(rows)
            rows.zip(ids) { row, id -> row.copy(id = id) }
        }
    }

    suspend fun markFast(date: LocalDate): Boolean = db.withTransaction {
        if (foodDao.countForDate(date) > 0) {
            false
        } else {
            fastDao.insert(FastDay(date))
            true
        }
    }

    suspend fun unmarkFast(date: LocalDate) = fastDao.delete(date)

    suspend fun updateEntry(entry: FoodEntry) = foodDao.update(entry)

    suspend fun deleteEntry(entry: FoodEntry) = foodDao.delete(entry)

    suspend fun restoreEntry(entry: FoodEntry) {
        db.withTransaction {
            fastDao.delete(entry.date)
            foodDao.insertAll(listOf(entry))
        }
    }
}
