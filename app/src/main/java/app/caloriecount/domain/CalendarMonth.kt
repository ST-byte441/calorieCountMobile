package app.caloriecount.domain

import java.time.LocalDate
import java.time.YearMonth

/** How a day looks in the calendar. [NONE] is for days with nothing to say: today while empty, the future, and before first use. */
enum class CalendarMark { LOGGED, FAST, NOT_LOGGED, NONE }

data class CalendarDay(val date: LocalDate, val mark: CalendarMark)

/** [firstUsed] is the earliest logged or fast day; empty days before it weren't forgotten. */
fun calendarDays(summaries: List<DaySummary>, firstUsed: LocalDate?): List<CalendarDay> = summaries.map { day ->
    CalendarDay(
        day.date,
        when (day.state) {
            DayState.LOGGED -> CalendarMark.LOGGED
            DayState.FAST -> CalendarMark.FAST
            DayState.MISSING ->
                if (firstUsed != null && day.date.isAfter(firstUsed)) CalendarMark.NOT_LOGGED else CalendarMark.NONE
            DayState.EMPTY_TODAY, DayState.FUTURE -> CalendarMark.NONE
        },
    )
}

/** Empty cells before the 1st in a grid whose weeks start on Monday. */
fun leadingBlanks(month: YearMonth): Int = month.atDay(1).dayOfWeek.value - 1
