package app.caloriecount.ui.trends

import app.caloriecount.data.db.WeightEntry
import app.caloriecount.domain.DayState
import app.caloriecount.domain.DaySummary
import app.caloriecount.domain.Period
import app.caloriecount.domain.PeriodStats
import app.caloriecount.domain.TrendRange
import app.caloriecount.ui.format.formatCalories
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class BarKind { NORMAL, OVER, FAST, MISSING, NONE }

data class CalorieBar(val date: LocalDate, val calories: Int, val goal: Int, val kind: BarKind)

fun calorieBars(days: List<DaySummary>): List<CalorieBar> = days.map { d ->
    when (d.state) {
        DayState.LOGGED -> CalorieBar(d.date, d.calories, d.goal, if (d.isOver) BarKind.OVER else BarKind.NORMAL)
        DayState.FAST -> CalorieBar(d.date, 0, d.goal, BarKind.FAST)
        DayState.MISSING -> CalorieBar(d.date, 0, d.goal, BarKind.MISSING)
        DayState.EMPTY_TODAY, DayState.FUTURE -> CalorieBar(d.date, 0, d.goal, BarKind.NONE)
    }
}

fun summaryText(stats: PeriodStats): String {
    val parts = mutableListOf(
        "Total ${formatCalories(stats.totalCalories)}",
        "Avg ${stats.averageCalories?.let { formatCalories(it) } ?: "—"}/day",
        "${stats.fastDays} fast",
        "${stats.missingDays} not logged",
        "${stats.daysOver} over",
    )
    stats.weightChangeLb?.let { c ->
        val sign = if (c < 0) "−" else "+"
        parts += sign + String.format(Locale.US, "%.1f", kotlin.math.abs(c)) + " lb"
    }
    return parts.joinToString(" · ")
}

private val dayFmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

fun periodLabel(range: TrendRange, period: Period): String = when (range) {
    TrendRange.MONTH -> monthFmt.format(period.start)
    else -> "${dayFmt.format(period.start)} – ${dayFmt.format(period.end)}"
}

data class TrendsUiState(
    val range: TrendRange,
    val period: Period,
    val label: String,
    val bars: List<CalorieBar>,
    val weights: List<WeightEntry>,
    val goalWeightLb: Double?,
    val summary: String,
    val canGoForward: Boolean,
)
