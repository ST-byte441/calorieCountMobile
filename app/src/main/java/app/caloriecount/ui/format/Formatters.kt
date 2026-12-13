package app.caloriecount.ui.format

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayHeader = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val shortDate = DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.US)

fun formatDayHeader(d: LocalDate): String = dayHeader.format(d)

fun formatShortDate(d: LocalDate): String = shortDate.format(d)

fun formatCalories(n: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(n)

fun formatWeight(lb: Double): String = String.format(Locale.US, "%.1f lb", lb)

fun remainingText(total: Int, goal: Int): String =
    if (total > goal) "+${formatCalories(total - goal)} over" else "${formatCalories(goal - total)} left"
