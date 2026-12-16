package app.caloriecount.domain

import app.caloriecount.data.db.WeightLog
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToLong

/**
 * The stats under the calorie chart. A counted day is a logged day (its calories) or a fast day (0); days not logged,
 * today before anything is logged, and future days are left out of every average.
 */
data class PeriodStats(
    val averagePerDay: Int?,
    /** Month and 3M only. */
    val averagePerWeek: Int?,
    /** 3M only. */
    val averagePerMonth: Int?,
    val daysOver: Int,
    val fastDays: Int,
    val missingDays: Int,
    val weightChangeLb: Double?,
    /** Days between the two weigh-ins behind [weightChangeLb]; null when it is null. */
    val weightSpanDays: Int? = null,
)

/** [days] covers at least [period] widened to whole weeks; days outside [period] only feed avg/week. */
fun periodStats(range: TrendRange, period: Period, days: List<DaySummary>, weightsInPeriod: List<WeightLog>): PeriodStats {
    val inPeriod = days.filter { !it.date.isBefore(period.start) && !it.date.isAfter(period.end) }
    val counted = inPeriod.filter { it.isCounted }
    val total = counted.sumOf { it.calories.toLong() }
    // Half-up integer rounding of total / counted.
    val average = if (counted.isEmpty()) null else ((2L * total + counted.size) / (2L * counted.size)).toInt()
    val sorted = firstOfEachDay(weightsInPeriod)
    val change = if (sorted.size < 2) null
    else ((sorted.last().weightLb - sorted.first().weightLb) * 10).roundToLong() / 10.0
    val span = if (sorted.size < 2) null else ChronoUnit.DAYS.between(sorted.first().date, sorted.last().date).toInt()
    return PeriodStats(
        averagePerDay = average,
        averagePerWeek = if (range == TrendRange.WEEK) null else averageOfEstimates(weekGroups(period, days)),
        averagePerMonth = if (range == TrendRange.THREE_MONTHS) averageOfEstimates(monthGroups(inPeriod)) else null,
        daysOver = inPeriod.count { it.isOver },
        fastDays = inPeriod.count { it.state == DayState.FAST },
        missingDays = inPeriod.count { it.state == DayState.MISSING },
        weightChangeLb = change,
        weightSpanDays = span,
    )
}

/** Each Monday–Sunday week overlapping [period], with all 7 of its days, paired with its length. */
private fun weekGroups(period: Period, days: List<DaySummary>): List<Pair<List<DaySummary>, Int>> {
    val weeks = period.wholeWeeks()
    return days.filter { !it.date.isBefore(weeks.start) && !it.date.isAfter(weeks.end) }
        .groupBy { it.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        .values.map { it to 7 }
}

/** Each calendar month in the period, paired with its length. */
private fun monthGroups(inPeriod: List<DaySummary>): List<Pair<List<DaySummary>, Int>> =
    inPeriod.groupBy { YearMonth.from(it.date) }.map { (month, days) -> days to month.lengthOfMonth() }

/**
 * Each group's estimate is its counted days' average × its length, so a forgotten day is filled in rather than counted
 * as 0. The mean of the estimates of groups with a counted day, rounded half-up once.
 */
private fun averageOfEstimates(groups: List<Pair<List<DaySummary>, Int>>): Int? {
    val estimates = groups.mapNotNull { (days, length) ->
        val counted = days.filter { it.isCounted }
        if (counted.isEmpty()) null else counted.sumOf { it.calories.toDouble() } / counted.size * length
    }
    return if (estimates.isEmpty()) null else Math.round(estimates.average()).toInt()
}

private val DaySummary.isCounted: Boolean get() = state == DayState.LOGGED || state == DayState.FAST
