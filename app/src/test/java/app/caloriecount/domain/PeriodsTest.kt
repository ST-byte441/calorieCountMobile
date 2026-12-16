package app.caloriecount.domain

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals

class PeriodsTest {
    private fun d(m: Int, day: Int, y: Int = 2026) = LocalDate.of(y, m, day)
    private val dec12 = d(12, 12)

    @Test fun week() = assertEquals(Period(d(12, 7), d(12, 13)), periodContaining(TrendRange.WEEK, dec12))
    @Test fun month() = assertEquals(Period(d(12, 1), d(12, 31)), periodContaining(TrendRange.MONTH, dec12))
    @Test fun threeMonths() =
        assertEquals(Period(d(10, 1), d(12, 31)), periodContaining(TrendRange.THREE_MONTHS, dec12))
    @Test fun threeMonthsAcrossYear() =
        assertEquals(Period(d(11, 1), d(1, 31, 2027)), periodContaining(TrendRange.THREE_MONTHS, d(1, 15, 2027)))
    @Test fun wholeWeeks() {
        assertEquals(Period(d(11, 30), d(1, 3, 2027)), Period(d(12, 1), d(12, 31)).wholeWeeks())
        assertEquals(Period(d(12, 7), d(12, 13)), Period(d(12, 7), d(12, 13)).wholeWeeks())
    }
    @Test fun weekShift() =
        assertEquals(Period(d(11, 30), d(12, 6)), periodContaining(TrendRange.WEEK, dec12).shift(TrendRange.WEEK, -1))
    @Test fun monthShiftBack() =
        assertEquals(Period(d(11, 1), d(11, 30)), periodContaining(TrendRange.MONTH, dec12).shift(TrendRange.MONTH, -1))
    @Test fun monthShiftToFeb() =
        assertEquals(
            Period(d(2, 1, 2027), d(2, 28, 2027)),
            periodContaining(TrendRange.MONTH, d(1, 31, 2027)).shift(TrendRange.MONTH, 1),
        )
    @Test fun threeMonthsShift() {
        val p = periodContaining(TrendRange.THREE_MONTHS, dec12)
        val back = p.shift(TrendRange.THREE_MONTHS, -1)
        assertEquals(Period(d(7, 1), d(9, 30)), back)
        assertEquals(p, back.shift(TrendRange.THREE_MONTHS, 1))
    }
}
