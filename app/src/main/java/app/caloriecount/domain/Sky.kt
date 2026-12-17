package app.caloriecount.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos

/** Sunrise 6–9 am, midday 9 am–1 pm, afternoon 1–3 pm, sunset 3–6 pm, night 6 pm–6 am. */
enum class TimeOfDay { SUNRISE, MIDDAY, AFTERNOON, SUNSET, NIGHT }

fun timeOfDay(minuteOfDay: Int): TimeOfDay = when (minuteOfDay) {
    in 360..539 -> TimeOfDay.SUNRISE
    in 540..779 -> TimeOfDay.MIDDAY
    in 780..899 -> TimeOfDay.AFTERNOON
    in 900..1079 -> TimeOfDay.SUNSET
    else -> TimeOfDay.NIGHT
}

fun isSunUp(minuteOfDay: Int): Boolean = minuteOfDay in 360..1079

/** Position along the arc, 0 at the left and 1 at the right. The sun runs 6 am to 6 pm, the moon 6 pm to 6 am. */
fun arcFraction(minuteOfDay: Int): Float =
    if (isSunUp(minuteOfDay)) (minuteOfDay - 360) / 720f
    else Math.floorMod(minuteOfDay - 1080, 1440) / 720f

data class MoonPhase(val ageDays: Double, val illuminated: Double, val waxing: Boolean)

private const val SYNODIC_MONTH_DAYS = 29.530588853
private val REFERENCE_NEW_MOON: Instant = Instant.parse("2000-01-06T18:14:00Z")

fun moonPhase(date: LocalDate, minuteOfDay: Int, zone: ZoneId): MoonPhase {
    // ZonedDateTime.of moves a time inside a DST gap forward, so this never throws.
    val instant = ZonedDateTime.of(date, LocalTime.of(minuteOfDay / 60, minuteOfDay % 60), zone).toInstant()
    val daysSince = (instant.epochSecond - REFERENCE_NEW_MOON.epochSecond) / 86_400.0
    val age = daysSince - Math.floor(daysSince / SYNODIC_MONTH_DAYS) * SYNODIC_MONTH_DAYS
    return MoonPhase(
        ageDays = age,
        illuminated = (1 - cos(2 * PI * age / SYNODIC_MONTH_DAYS)) / 2,
        waxing = age < SYNODIC_MONTH_DAYS / 2,
    )
}
