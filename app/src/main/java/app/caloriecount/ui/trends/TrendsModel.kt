package app.caloriecount.ui.trends

import app.caloriecount.data.db.WeightLog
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

/** One stat under the calorie chart: a number above a short label. */
data class StatTile(val value: String, val label: String)

/** Avg/day, then avg/week (Month, 3M) and avg/month (3M), then the day counts. An average with nothing to count is "—". */
fun statTiles(range: TrendRange, stats: PeriodStats): List<StatTile> = buildList {
    add(StatTile(stats.averagePerDay.orDash(), "avg/day"))
    if (range != TrendRange.WEEK) add(StatTile(stats.averagePerWeek.orDash(), "avg/week"))
    if (range == TrendRange.THREE_MONTHS) add(StatTile(stats.averagePerMonth.orDash(), "avg/month"))
    add(StatTile(stats.daysOver.toString(), "over goal"))
    add(StatTile(stats.fastDays.toString(), "fast"))
    add(StatTile(stats.missingDays.toString(), "not logged"))
}

private fun Int?.orDash(): String = this?.let { formatCalories(it) } ?: "—"

/** "−0.6 lb" or "+0.4 lb"; null without two days of weigh-ins. */
fun weightChangeText(stats: PeriodStats): String? = stats.weightChangeLb?.let { c ->
    val sign = if (c < 0) "−" else "+"
    sign + String.format(Locale.US, "%.1f", kotlin.math.abs(c)) + " lb"
}

private val dayFmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
private val shortMonthFmt = DateTimeFormatter.ofPattern("MMM", Locale.US)
private val shortMonthYearFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)

fun periodLabel(range: TrendRange, period: Period): String = when (range) {
    TrendRange.MONTH -> monthFmt.format(period.start)
    // "Oct – Dec 2026", or "Nov 2026 – Jan 2027" across a year.
    TrendRange.THREE_MONTHS ->
        if (period.start.year == period.end.year) "${shortMonthFmt.format(period.start)} – ${shortMonthYearFmt.format(period.end)}"
        else "${shortMonthYearFmt.format(period.start)} – ${shortMonthYearFmt.format(period.end)}"
    else -> "${dayFmt.format(period.start)} – ${dayFmt.format(period.end)}"
}

data class TrendsUiState(
    val range: TrendRange,
    val period: Period,
    val label: String,
    val bars: List<CalorieBar>,
    val weights: List<WeightLog>,
    val goalWeightLb: Double?,
    /** Empty until the period has loaded. */
    val tiles: List<StatTile>,
    val weightChange: String?,
    val canGoForward: Boolean,
)
