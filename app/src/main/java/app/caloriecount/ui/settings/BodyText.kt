package app.caloriecount.ui.settings

import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BmiCategory
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.GoalReason
import app.caloriecount.domain.Pace
import app.caloriecount.ui.format.formatCalories
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

const val AGE_LIMIT_TEXT = "This works for ages 20 to 80."

val BmiCategory.label: String
    get() = when (this) {
        BmiCategory.SEVERE_THINNESS -> "Severe thinness"
        BmiCategory.MODERATE_THINNESS -> "Moderate thinness"
        BmiCategory.MILD_THINNESS -> "Mild thinness"
        BmiCategory.NORMAL -> "Normal"
        BmiCategory.OVERWEIGHT -> "Overweight"
        BmiCategory.OBESE_1 -> "Obese class I"
        BmiCategory.OBESE_2 -> "Obese class II"
        BmiCategory.OBESE_3 -> "Obese class III"
    }

val ActivityLevel.label: String
    get() = when (this) {
        ActivityLevel.SEDENTARY -> "Sedentary: little or no exercise"
        ActivityLevel.LIGHT -> "Exercise 1-3 times/week"
        ActivityLevel.MODERATE -> "Exercise 4-5 times/week"
        ActivityLevel.ACTIVE -> "Daily exercise, or intense exercise 3-4 times/week"
        ActivityLevel.VERY_ACTIVE -> "Intense exercise 6-7 times/week"
        ActivityLevel.EXTREME -> "Very intense exercise daily, or physical job"
    }

/** Pounds a week. */
val Pace.label: String get() = lbPerWeek.toString().removeSuffix(".0")

/** Why the suggestion isn't the cut that was asked for, or null when it is. */
fun reasonText(reason: GoalReason, details: BodyDetails): String? = when (reason) {
    GoalReason.PACE -> null
    GoalReason.UNDERWEIGHT -> "Your BMI is below the healthy range, so this doesn't include a cut."
    GoalReason.AT_GOAL_WEIGHT -> "You've reached your goal weight, so this keeps you there."
    GoalReason.NO_SAFE_CUT -> "There's no safe cut to suggest at your size and activity."
    GoalReason.MINIMUM ->
        "${formatCalories(details.sex.minimumCalories)} is the lowest we suggest, so you'd lose less than ${details.pace.label} lb a week."
}

/** Material's date picker works in UTC, whatever zone the phone is in. */
fun birthdayFromPicker(utcMillis: Long): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

fun birthdayToPicker(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
