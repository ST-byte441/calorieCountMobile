package app.caloriecount.domain

import app.caloriecount.data.db.CalorieGoal
import app.caloriecount.data.db.DateTotal
import java.time.LocalDate

enum class DayState { LOGGED, FAST, MISSING, EMPTY_TODAY, FUTURE }

fun dayState(date: LocalDate, entryCount: Int, isFast: Boolean, today: LocalDate): DayState = when {
    date.isAfter(today) -> DayState.FUTURE
    entryCount > 0 -> DayState.LOGGED
    isFast -> DayState.FAST
    date == today -> DayState.EMPTY_TODAY
    else -> DayState.MISSING
}

data class DaySummary(val date: LocalDate, val state: DayState, val calories: Int, val goal: Int) {
    val isOver: Boolean get() = state == DayState.LOGGED && calories > goal
}

fun buildDaySummaries(
    period: Period,
    totals: List<DateTotal>,
    fastDates: Set<LocalDate>,
    goals: List<CalorieGoal>,
    today: LocalDate,
): List<DaySummary> {
    val byDate = totals.associateBy { it.date }
    return generateSequence(period.start) { it.plusDays(1) }
        .takeWhile { !it.isAfter(period.end) }
        .map { date ->
            val total = byDate[date]
            val count = total?.entryCount ?: 0
            DaySummary(
                date = date,
                state = dayState(date, count, date in fastDates, today),
                calories = total?.calories ?: 0,
                goal = goalFor(date, goals),
            )
        }.toList()
}
