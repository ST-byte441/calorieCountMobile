package app.caloriecount.ui.trends

import app.caloriecount.data.db.CalorieGoal
import app.caloriecount.data.db.DateTotal
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.Period
import app.caloriecount.domain.PeriodStats
import app.caloriecount.domain.TrendRange
import app.caloriecount.domain.buildDaySummaries
import app.caloriecount.domain.periodContaining
import app.caloriecount.domain.periodStats
import java.time.LocalDate
import org.junit.Assert.assertEquals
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

    @Test fun summaryTextExample() {
        val stats = periodStats(TrendRange.WEEK, Period(d(7), d(13)), days, listOf(WeightLog(date = d(7), minuteOfDay = null, weightLb = 182.4), WeightLog(date = d(11), minuteOfDay = null, weightLb = 181.8)))
        assertEquals("Avg 1,375/day · 1 fast · 1 not logged · 1 over · −0.6 lb", summaryText(stats))
    }

    @Test fun summaryTextPositiveChange() {
        assertEquals(
            "Avg 1,000/day · 0 fast · 0 not logged · 0 over · +0.4 lb",
            summaryText(PeriodStats(1000, null, null, 0, 0, 0, 0.4)),
        )
    }

    @Test fun summaryTextNoData() {
        assertEquals(
            "Avg —/day · 0 fast · 5 not logged · 0 over",
            summaryText(PeriodStats(null, null, null, 0, 0, 5, null)),
        )
    }

    @Test fun periodLabels() {
        val t = d(12)
        assertEquals("Dec 7 – Dec 13", periodLabel(TrendRange.WEEK, periodContaining(TrendRange.WEEK, t)))
        assertEquals("December 2026", periodLabel(TrendRange.MONTH, periodContaining(TrendRange.MONTH, t)))
        assertEquals("Sep 14 – Dec 13", periodLabel(TrendRange.THREE_MONTHS, periodContaining(TrendRange.THREE_MONTHS, t)))
    }
}
