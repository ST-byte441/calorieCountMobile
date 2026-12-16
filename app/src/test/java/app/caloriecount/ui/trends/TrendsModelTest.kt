package app.caloriecount.ui.trends

import app.caloriecount.data.db.CalorieGoal
import app.caloriecount.data.db.DateTotal
import app.caloriecount.domain.Period
import app.caloriecount.domain.PeriodStats
import app.caloriecount.domain.TrendRange
import app.caloriecount.domain.buildDaySummaries
import app.caloriecount.domain.periodContaining
import app.caloriecount.domain.periodStats
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrendsModelTest {
    private fun d(day: Int) = LocalDate.of(2026, 12, day)
    private val today = d(12)
    private val week = Period(d(7), d(13))
    private val days = buildDaySummaries(
        week,
        listOf(DateTotal(d(7), 2100, 2), DateTotal(d(8), 1500, 1), DateTotal(d(11), 1900, 3)),
        setOf(d(9)), listOf(CalorieGoal(d(1), 2000)), today,
    )

    @Test fun calorieBarsKinds() {
        val kinds = calorieBars(days).map { it.kind }
        assertEquals(
            listOf(BarKind.OVER, BarKind.NORMAL, BarKind.FAST, BarKind.MISSING, BarKind.NORMAL, BarKind.NONE, BarKind.NONE),
            kinds,
        )
        assertEquals(0, calorieBars(days)[2].calories)
    }

    private fun stats(week: Int? = null, month: Int? = null, perDay: Int? = 1375, change: Double? = null) =
        PeriodStats(perDay, week, month, daysOver = 1, fastDays = 1, missingDays = 1, weightChangeLb = change)

    @Test fun tilesForWeek() {
        val stats = periodStats(TrendRange.WEEK, week, days, emptyList())
        assertEquals(
            listOf(StatTile("1,375", "avg/day"), StatTile("1", "over goal"), StatTile("1", "fast"), StatTile("1", "not logged")),
            statTiles(TrendRange.WEEK, stats),
        )
    }

    @Test fun tilesForMonth() {
        assertEquals(
            listOf("avg/day", "avg/week", "over goal", "fast", "not logged"),
            statTiles(TrendRange.MONTH, stats(week = 12940)).map { it.label },
        )
        assertEquals(StatTile("12,940", "avg/week"), statTiles(TrendRange.MONTH, stats(week = 12940))[1])
    }

    @Test fun tilesForThreeMonths() {
        val tiles = statTiles(TrendRange.THREE_MONTHS, stats(week = 12940, month = 54267))
        assertEquals(listOf("avg/day", "avg/week", "avg/month", "over goal", "fast", "not logged"), tiles.map { it.label })
        assertEquals("54,267", tiles[2].value)
    }

    @Test fun emptyAverageShowsDash() {
        assertEquals(StatTile("—", "avg/day"), statTiles(TrendRange.WEEK, stats(perDay = null)).first())
        // Nothing logged yet this month: the tiles stay, with a dash.
        assertEquals(
            listOf(StatTile("—", "avg/day"), StatTile("—", "avg/week"), StatTile("—", "avg/month")),
            statTiles(TrendRange.THREE_MONTHS, stats(perDay = null)).take(3),
        )
    }

    @Test fun weightChangeSigns() {
        assertEquals("−0.6 lb", weightChangeText(stats(change = -0.6)))
        assertEquals("+0.4 lb", weightChangeText(stats(change = 0.4)))
        assertNull(weightChangeText(stats(change = null)))
    }

    @Test fun periodLabels() {
        val t = d(12)
        assertEquals("Dec 7 – Dec 13", periodLabel(TrendRange.WEEK, periodContaining(TrendRange.WEEK, t)))
        assertEquals("December 2026", periodLabel(TrendRange.MONTH, periodContaining(TrendRange.MONTH, t)))
        assertEquals("Oct – Dec 2026", periodLabel(TrendRange.THREE_MONTHS, periodContaining(TrendRange.THREE_MONTHS, t)))
        assertEquals(
            "Nov 2026 – Jan 2027",
            periodLabel(TrendRange.THREE_MONTHS, periodContaining(TrendRange.THREE_MONTHS, LocalDate.of(2027, 1, 15))),
        )
    }
}
