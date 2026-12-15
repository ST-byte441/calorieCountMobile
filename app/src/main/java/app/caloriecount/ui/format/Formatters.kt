package app.caloriecount.ui.format

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayHeader = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val dayHeaderWithYear = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)
private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
private val fullDay = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)
private val shortDate = DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.US)

fun formatDayHeader(d: LocalDate): String = dayHeader.format(d)

/** Adds the year when it isn't [today]'s. */
fun formatDayHeader(d: LocalDate, today: LocalDate): String =
    if (d.year == today.year) formatDayHeader(d) else dayHeaderWithYear.format(d)

fun formatMonth(m: YearMonth): String = monthYear.format(m)

/** For screen readers. */
fun formatFullDay(d: LocalDate): String = fullDay.format(d)

fun formatShortDate(d: LocalDate): String = shortDate.format(d)

fun formatCalories(n: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(n)

fun formatWeight(lb: Double): String = String.format(Locale.US, "%.1f lb", lb)

fun remainingText(total: Int, goal: Int): String =
    if (total > goal) "+${formatCalories(total - goal)} over" else "${formatCalories(goal - total)} left"

/** "6:58 am": lowercase am/pm, no leading zero. */
fun formatClock(minuteOfDay: Int): String {
    val hour = minuteOfDay / 60
    val h12 = if (hour % 12 == 0) 12 else hour % 12
    return String.format(Locale.US, "%d:%02d %s", h12, minuteOfDay % 60, if (hour < 12) "am" else "pm")
}
