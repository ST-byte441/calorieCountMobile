package app.caloriecount.ui.trends

import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.DayState
import app.caloriecount.domain.DaySummary
import app.caloriecount.domain.Period
import app.caloriecount.domain.PeriodStats
import app.caloriecount.domain.TrendRange
import app.caloriecount.domain.weightRates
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

/** One stat tile: a number above a short label. */
data class StatTile(val value: String, val label: String)

/** Avg/day, then avg/week (Month, 3M) and avg/month (3M). An average with nothing to count is "—". */
fun statTiles(range: TrendRange, stats: PeriodStats): List<StatTile> = buildList {
    add(StatTile(stats.averagePerDay.orDash(), "avg/day"))
    if (range != TrendRange.WEEK) add(StatTile(stats.averagePerWeek.orDash(), "avg/week"))
    if (range == TrendRange.THREE_MONTHS) add(StatTile(stats.averagePerMonth.orDash(), "avg/month"))
}

private fun Int?.orDash(): String = this?.let { formatCalories(it) } ?: "—"

/** "4 over goal · 2 fast · 3 not logged", under the average tiles. */
fun countsText(stats: PeriodStats): String =
    "${stats.daysOver} over goal · ${stats.fastDays} fast · ${stats.missingDays} not logged"

/** Total since the first weigh-in ever, then the period's change ("—" without two weighed days); none without a total. */
fun weightTiles(totalLb: Double?, stats: PeriodStats): List<StatTile> =
    if (totalLb == null) emptyList()
    else listOf(StatTile(signedLb(totalLb), "total"), StatTile(stats.weightChangeLb?.let(::signedLb) ?: "—", "change"))

/** "−0.2 lb a week" (Month), plus " · −1.0 lb a month" (3M); null in Week or without a rate. */
fun weightRateText(range: TrendRange, stats: PeriodStats): String? {
    if (range == TrendRange.WEEK) return null
    val r = weightRates(stats.weightChangeLb, stats.weightSpanDays) ?: return null
    val week = "${rateLb(r.perWeekLb)} a week"
    return if (range == TrendRange.THREE_MONTHS) "$week · ${rateLb(r.perMonthLb)} a month" else week
}

/** Like [signedLb], but a rate that rounds to zero is "0.0 lb", so it can't read as a gain next to a loss. */
private fun rateLb(lb: Double): String = if (lb == 0.0) "0.0 lb" else signedLb(lb)

/** "−0.6 lb" or "+0.4 lb". */
private fun signedLb(lb: Double): String {
    val sign = if (lb < 0) "−" else "+"
    return sign + String.format(Locale.US, "%.1f", kotlin.math.abs(lb)) + " lb"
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
    /** Null until the period has loaded. */
    val counts: String?,
    /** Empty with fewer than two weigh-ins ever. */
    val weightTiles: List<StatTile>,
    val weightRate: String?,
    val canGoForward: Boolean,
)
