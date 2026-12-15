package app.caloriecount.domain

import app.caloriecount.data.db.WeightLog

/** Date, then untimed weigh-ins, then by time of day, then by id. */
val weighInOrder: Comparator<WeightLog> =
    compareBy<WeightLog>({ it.date }, { it.minuteOfDay != null }, { it.minuteOfDay ?: 0 }, { it.id })

/** The first weigh-in of each date, in date order. */
fun firstOfEachDay(logs: List<WeightLog>): List<WeightLog> =
    logs.sortedWith(weighInOrder).groupBy { it.date }.values.map { it.first() }

/** The last weigh-in of the day, or null when the list is empty. [logs] should all be from one day. */
fun lastOfDay(logs: List<WeightLog>): WeightLog? = logs.maxWithOrNull(weighInOrder)
