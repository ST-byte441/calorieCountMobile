package app.caloriecount.domain

import app.caloriecount.data.db.WeightEntry
import kotlin.math.roundToLong

data class PeriodStats(
    val totalCalories: Int,
    val averageCalories: Int?,
    val fastDays: Int,
    val missingDays: Int,
    val daysOver: Int,
    val weightChangeLb: Double?,
)

fun periodStats(days: List<DaySummary>, weightsInPeriod: List<WeightEntry>): PeriodStats {
    val logged = days.filter { it.state == DayState.LOGGED }
    val fast = days.count { it.state == DayState.FAST }
    val total = logged.sumOf { it.calories }
    val counted = logged.size + fast
    // Half-up integer rounding of total / counted.
    val average = if (counted == 0) null else ((2L * total + counted) / (2L * counted)).toInt()
    val sorted = weightsInPeriod.sortedBy { it.date }
    val change = if (sorted.size < 2) null
    else ((sorted.last().weightLb - sorted.first().weightLb) * 10).roundToLong() / 10.0
    return PeriodStats(
        totalCalories = total,
        averageCalories = average,
        fastDays = fast,
        missingDays = days.count { it.state == DayState.MISSING },
        daysOver = days.count { it.isOver },
        weightChangeLb = change,
    )
}
