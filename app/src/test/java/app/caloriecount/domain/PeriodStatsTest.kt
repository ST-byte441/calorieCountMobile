package app.caloriecount.domain

import app.caloriecount.data.db.CalorieGoal
import app.caloriecount.data.db.DateTotal
import app.caloriecount.data.db.WeightLog
import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull

class PeriodStatsTest {
    private fun d(day: Int) = LocalDate.of(2026, 12, day)
    private val today = d(12)
    private val week = Period(d(7), d(13))
    private val goals = listOf(CalorieGoal(d(1), 2000))

    @Test fun weekExample() {
        val days = buildDaySummaries(
            week,
            listOf(DateTotal(d(7), 2100, 2), DateTotal(d(8), 1500, 1), DateTotal(d(11), 1900, 3)),
            setOf(d(9)), goals, today,
        )
        assertEquals(7, days.size)
        val stats = periodStats(days, listOf(WeightLog(date = d(7), minuteOfDay = null, weightLb = 182.4), WeightLog(date = d(11), minuteOfDay = null, weightLb = 181.8)))
        assertEquals(PeriodStats(5500, 1375, 1, 1, 1, -0.6), stats)
    }

    @Test fun changeUsesFirstOfEachDay() {
        val days = buildDaySummaries(week, emptyList(), emptySet(), goals, today)
        val stats = periodStats(
            days,
            listOf(
                WeightLog(id = 2, date = d(1), minuteOfDay = 20 * 60, weightLb = 183.0),
                WeightLog(id = 1, date = d(1), minuteOfDay = 6 * 60, weightLb = 180.0),
                WeightLog(id = 4, date = d(7), minuteOfDay = null, weightLb = 181.0),
                WeightLog(id = 3, date = d(7), minuteOfDay = 7 * 60, weightLb = 179.0),
            ),
        )
        assertEquals(1.0, stats.weightChangeLb!!, 0.0001)
    }

    @Test fun futureAndTodayAreNotMissing() {
        val stats = periodStats(buildDaySummaries(week, emptyList(), emptySet(), goals, today), emptyList())
        assertEquals(5, stats.missingDays)
        assertNull(stats.averageCalories)
        assertEquals(0, stats.totalCalories)
        assertNull(stats.weightChangeLb)
    }

    @Test fun fastDayNeverOver() {
        assertFalse(DaySummary(d(9), DayState.FAST, 0, 0).isOver)
    }

    @Test fun averageRoundsHalfUp() {
        val days = listOf(
            DaySummary(d(7), DayState.LOGGED, 1001, 2000),
            DaySummary(d(8), DayState.LOGGED, 1000, 2000),
        )
        assertEquals(1001, periodStats(days, emptyList()).averageCalories)
    }
}
