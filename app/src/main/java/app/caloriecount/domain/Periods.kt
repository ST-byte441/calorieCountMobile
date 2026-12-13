package app.caloriecount.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class TrendRange { WEEK, MONTH, THREE_MONTHS }

/** Inclusive on both ends. */
data class Period(val start: LocalDate, val end: LocalDate)

fun periodContaining(range: TrendRange, date: LocalDate): Period {
    val weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return when (range) {
        TrendRange.WEEK -> Period(weekStart, weekStart.plusDays(6))
        TrendRange.MONTH -> Period(date.withDayOfMonth(1), date.with(TemporalAdjusters.lastDayOfMonth()))
        TrendRange.THREE_MONTHS -> Period(weekStart.minusWeeks(12), weekStart.plusDays(6))
    }
}

fun Period.shift(range: TrendRange, by: Int): Period = when (range) {
    TrendRange.WEEK -> Period(start.plusWeeks(by.toLong()), end.plusWeeks(by.toLong()))
    TrendRange.MONTH -> periodContaining(range, start.plusMonths(by.toLong()))
    TrendRange.THREE_MONTHS -> Period(start.plusWeeks(13L * by), end.plusWeeks(13L * by))
}
