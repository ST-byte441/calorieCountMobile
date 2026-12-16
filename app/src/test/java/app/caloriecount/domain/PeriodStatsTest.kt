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
    private fun d(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)
    private val today = d(12)
    private val week = Period(d(7), d(13))
    private val december = Period(d(1), d(31))
    private val goals = listOf(CalorieGoal(d(1, 1), 2000))

    /** Summaries for [period] widened to whole weeks; unlisted past days are not logged. */
    private fun days(period: Period, today: LocalDate, logged: Map<LocalDate, Int>, fast: Set<LocalDate> = emptySet()) =
        buildDaySummaries(period.wholeWeeks(), logged.map { (date, cal) -> DateTotal(date, cal, 1) }, fast, goals, today)

    private fun range(from: LocalDate, to: LocalDate) = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()

    @Test fun weekExample() {
        val days = buildDaySummaries(
            week,
            listOf(DateTotal(d(7), 2100, 2), DateTotal(d(8), 1500, 1), DateTotal(d(11), 1900, 3)),
            setOf(d(9)), goals, today,
        )
        assertEquals(7, days.size)
        val stats = periodStats(
            TrendRange.WEEK, week, days,
            listOf(WeightLog(date = d(7), minuteOfDay = null, weightLb = 182.4), WeightLog(date = d(11), minuteOfDay = null, weightLb = 181.8)),
        )
        assertEquals(PeriodStats(1375, null, null, daysOver = 1, fastDays = 1, missingDays = 1, weightChangeLb = -0.6, weightSpanDays = 4), stats)
    }

    @Test fun changeUsesFirstOfEachDay() {
        val days = buildDaySummaries(week, emptyList(), emptySet(), goals, today)
        val stats = periodStats(
            TrendRange.WEEK, week, days,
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
        val stats = periodStats(TrendRange.WEEK, week, buildDaySummaries(week, emptyList(), emptySet(), goals, today), emptyList())
        assertEquals(5, stats.missingDays)
        assertNull(stats.averagePerDay)
        assertNull(stats.weightChangeLb)
        assertNull(stats.weightSpanDays)
    }

    @Test fun fastDayNeverOver() {
        assertFalse(DaySummary(d(9), DayState.FAST, 0, 0).isOver)
    }

    @Test fun averageRoundsHalfUp() {
        val days = listOf(
            DaySummary(d(7), DayState.LOGGED, 1001, 2000),
            DaySummary(d(8), DayState.LOGGED, 1000, 2000),
        )
        assertEquals(1001, periodStats(TrendRange.WEEK, Period(d(7), d(8)), days, emptyList()).averagePerDay)
    }

    @Test fun weekRangeHasOnlyDailyAverage() {
        val stats = periodStats(TrendRange.WEEK, week, days(week, today, range(d(7), d(11)).associateWith { 2000 }), emptyList())
        assertEquals(2000, stats.averagePerDay)
        assertNull(stats.averagePerWeek)
        assertNull(stats.averagePerMonth)
    }

    /** Mon and Wed forgotten: the week is filled in at its own daily average, not lowered. */
    @Test fun forgottenDaysDoNotLowerWeek() {
        val logged = listOf(d(8), d(10), d(11), d(12), d(13)).associateWith { 2000 }
        val stats = periodStats(TrendRange.MONTH, december, days(december, d(20), logged), emptyList())
        assertEquals(14000, stats.averagePerWeek)
        assertNull(stats.averagePerMonth)
    }

    @Test fun edgeWeekCountsWholeButNotInMonthCounts() {
        val logged = mapOf(d(11, 30) to 700) + range(d(1), d(6)).associateWith { 1400 } +
            listOf(d(8), d(10), d(11), d(12), d(13)).associateWith { 2000 } + mapOf(d(14) to 1000)
        val stats = periodStats(TrendRange.MONTH, december, days(december, d(15), logged), emptyList())
        // (9,100 + 14,000 + 7,000) / 3; the week of the 14th is estimated from the 14th alone.
        assertEquals(10033, stats.averagePerWeek)
        // December only: 19,400 over 12 days.
        assertEquals(1617, stats.averagePerDay)

        val fastNov30 = periodStats(TrendRange.MONTH, december, days(december, d(15), logged - d(11, 30), fast = setOf(d(11, 30))), emptyList())
        assertEquals(0, fastNov30.fastDays)
    }

    @Test fun fastDayCountsAsZero() {
        val logged = range(d(7), d(12)).associateWith { 2100 }
        val stats = periodStats(TrendRange.MONTH, december, days(december, d(20), logged, fast = setOf(d(13))), emptyList())
        assertEquals(12600, stats.averagePerWeek)
    }

    @Test fun emptyWeekIsSkipped() {
        val stats = periodStats(TrendRange.MONTH, december, days(december, d(20), range(d(7), d(13)).associateWith { 2000 }), emptyList())
        assertEquals(14000, stats.averagePerWeek)
    }

    @Test fun monthsEstimatedFromCountedDays() {
        val quarter = Period(d(10, 1), d(12, 31))
        val logged = range(d(10, 1), d(10, 31)).associateWith { 2000 } + range(d(11, 1), d(11, 10)).associateWith { 1500 } +
            range(d(1), d(14)).associateWith { 1800 }
        val stats = periodStats(TrendRange.THREE_MONTHS, quarter, days(quarter, d(15), logged), emptyList())
        // (62,000 + 45,000 + 55,800) / 3
        assertEquals(54267, stats.averagePerMonth)
    }

    @Test fun averagesRoundHalfUpOnce() {
        val logged = range(d(7), d(13)).associateWith { 2000 } + range(d(14), d(19)).associateWith { 2000 } + mapOf(d(20) to 2001)
        val stats = periodStats(TrendRange.MONTH, december, days(december, d(21), logged), emptyList())
        assertEquals(14001, stats.averagePerWeek)
    }
}
