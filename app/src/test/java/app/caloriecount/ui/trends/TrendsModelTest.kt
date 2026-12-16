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

    private fun stats(week: Int? = null, month: Int? = null, perDay: Int? = 1375, change: Double? = null, span: Int? = null) =
        PeriodStats(perDay, week, month, daysOver = 1, fastDays = 1, missingDays = 1, weightChangeLb = change, weightSpanDays = span)

    @Test fun tilesForWeek() {
        val stats = periodStats(TrendRange.WEEK, week, days, emptyList())
        assertEquals(listOf(StatTile("1,375", "avg/day")), statTiles(TrendRange.WEEK, stats))
    }

    @Test fun tilesForMonth() {
        assertEquals(
            listOf(StatTile("1,375", "avg/day"), StatTile("12,940", "avg/week")),
            statTiles(TrendRange.MONTH, stats(week = 12940)),
        )
    }

    @Test fun tilesForThreeMonths() {
        val tiles = statTiles(TrendRange.THREE_MONTHS, stats(week = 12940, month = 54267))
        assertEquals(listOf("avg/day", "avg/week", "avg/month"), tiles.map { it.label })
        assertEquals("54,267", tiles[2].value)
    }

    @Test fun emptyAverageShowsDash() {
        assertEquals(StatTile("—", "avg/day"), statTiles(TrendRange.WEEK, stats(perDay = null)).first())
        // Nothing logged yet this month: the tiles stay, with a dash.
        assertEquals(
            listOf(StatTile("—", "avg/day"), StatTile("—", "avg/week"), StatTile("—", "avg/month")),
            statTiles(TrendRange.THREE_MONTHS, stats(perDay = null)),
        )
    }

    @Test fun countsLine() {
        assertEquals("1 over goal · 1 fast · 1 not logged", countsText(stats()))
    }

    @Test fun weightTilesHiddenWithoutTotal() {
        assertEquals(emptyList<StatTile>(), weightTiles(null, stats(change = null)))
    }

    @Test fun weightTilesTotalOnlyWhenPeriodEmpty() {
        assertEquals(listOf(StatTile("−8.4 lb", "total"), StatTile("—", "change")), weightTiles(-8.4, stats(change = null)))
    }

    @Test fun weightTilesBoth() {
        assertEquals(StatTile("+0.4 lb", "change"), weightTiles(-8.4, stats(change = 0.4))[1])
    }

    @Test fun weightSigns() {
        assertEquals("−0.6 lb", weightTiles(-0.6, stats()).first().value)
        assertEquals("+0.4 lb", weightTiles(0.4, stats()).first().value)
        assertEquals("+0.0 lb", weightTiles(0.0, stats()).first().value)
    }

    /** A slow loss that rounds to 0.0 a week must not read "+0.0 lb a week" next to a falling monthly rate. */
    @Test fun zeroRateHasNoSign() {
        assertEquals("0.0 lb a week · −0.1 lb a month", weightRateText(TrendRange.THREE_MONTHS, stats(change = -0.2, span = 60)))
    }

    @Test fun rateTextPerRange() {
        val s = stats(change = -3.0, span = 30)
        assertNull(weightRateText(TrendRange.WEEK, s))
        assertEquals("−0.7 lb a week", weightRateText(TrendRange.MONTH, s))
        assertEquals("−0.7 lb a week · −3.0 lb a month", weightRateText(TrendRange.THREE_MONTHS, s))
        assertNull(weightRateText(TrendRange.THREE_MONTHS, stats(change = -3.0, span = 6)))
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
