package app.caloriecount.domain

import app.caloriecount.data.db.WeightLog
import kotlin.math.roundToLong

/** A period's weight change spread per week and per calendar month (30.4 days), each to 0.1 lb. */
data class WeightRates(val perWeekLb: Double, val perMonthLb: Double)

/** Rates need two weigh-ins at least 7 days apart, so a short blip isn't shown as a trend. */
fun weightRates(changeLb: Double?, spanDays: Int?): WeightRates? {
    if (changeLb == null || spanDays == null || spanDays < 7) return null
    val perDay = changeLb / spanDays
    return WeightRates(round1(perDay * 7), round1(perDay * 30.4))
}

/** The latest weigh-in ever minus the first ever; null with fewer than two weigh-ins. */
fun totalChangeLb(first: WeightLog?, last: WeightLog?): Double? =
    if (first == null || last == null || first.id == last.id) null else round1(last.weightLb - first.weightLb)

private fun round1(x: Double): Double = (x * 10).roundToLong() / 10.0
