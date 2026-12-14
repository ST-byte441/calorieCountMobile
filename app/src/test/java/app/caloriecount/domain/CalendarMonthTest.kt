package app.caloriecount.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CalendarMonthTest {
    private val dec = YearMonth.of(2026, 12)
    private fun d(day: Int) = LocalDate.of(2026, 12, day)
    private fun summary(day: Int, state: DayState) = DaySummary(d(day), state, 0, 2000)

    private fun marks(first: LocalDate?, vararg states: Pair<Int, DayState>) =
        calendarDays(states.map { summary(it.first, it.second) }, first).associate { it.date.dayOfMonth to it.mark }

    @Test fun eachStateHasItsOwnMark() {
        assertEquals(
            mapOf(
                1 to CalendarMark.LOGGED, 2 to CalendarMark.FAST, 3 to CalendarMark.NOT_LOGGED,
                4 to CalendarMark.NONE, 5 to CalendarMark.NONE,
            ),
            marks(
                d(1), 1 to DayState.LOGGED, 2 to DayState.FAST, 3 to DayState.MISSING,
                4 to DayState.EMPTY_TODAY, 5 to DayState.FUTURE,
            ),
        )
    }

    @Test fun daysBeforeFirstUseAreNotForgotten() {
        assertEquals(
            mapOf(1 to CalendarMark.NONE, 2 to CalendarMark.LOGGED, 3 to CalendarMark.NOT_LOGGED),
            marks(d(2), 1 to DayState.MISSING, 2 to DayState.LOGGED, 3 to DayState.MISSING),
        )
        assertEquals(mapOf(1 to CalendarMark.NONE), marks(null, 1 to DayState.MISSING))
    }

    @Test fun weeksStartOnMonday() {
        assertEquals(1, leadingBlanks(dec)) // Dec 1, 2026 is a Tuesday
        assertEquals(0, leadingBlanks(YearMonth.of(2026, 6))) // Monday
        assertEquals(6, leadingBlanks(YearMonth.of(2026, 11))) // Sunday
    }
}
