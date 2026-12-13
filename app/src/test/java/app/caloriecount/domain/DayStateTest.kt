package app.caloriecount.domain

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals

class DayStateTest {
    private val today = LocalDate.of(2026, 12, 12)
    private fun s(day: Int, n: Int, fast: Boolean) = dayState(LocalDate.of(2026, 12, day), n, fast, today)

    @Test fun future() = assertEquals(DayState.FUTURE, s(13, 0, false))
    @Test fun emptyToday() = assertEquals(DayState.EMPTY_TODAY, s(12, 0, false))
    @Test fun loggedToday() = assertEquals(DayState.LOGGED, s(12, 2, false))
    @Test fun fast() = assertEquals(DayState.FAST, s(11, 0, true))
    @Test fun missing() = assertEquals(DayState.MISSING, s(11, 0, false))
    @Test fun fastToday() = assertEquals(DayState.FAST, s(12, 0, true))
}
