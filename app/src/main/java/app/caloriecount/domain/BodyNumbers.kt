package app.caloriecount.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** [minimumCalories] is the lowest goal the app suggests. A lower one can still be typed. */
enum class Sex(val minimumCalories: Int) { MALE(1500), FEMALE(1200) }

/** [factor] times the BMR is what keeps the weight the same. */
enum class ActivityLevel(val factor: Double) {
    SEDENTARY(1.2), LIGHT(1.375), MODERATE(1.465), ACTIVE(1.55), VERY_ACTIVE(1.725), EXTREME(1.9)
}

enum class Pace(val lbPerWeek: Double) { HALF(0.5), ONE(1.0), ONE_AND_HALF(1.5), TWO(2.0) }

enum class BmiCategory { SEVERE_THINNESS, MODERATE_THINNESS, MILD_THINNESS, NORMAL, OVERWEIGHT, OBESE_1, OBESE_2, OBESE_3 }

/** What the owner typed in for the goal suggestion. The weight comes from the latest weigh-in. */
data class BodyDetails(
    val heightIn: Int,
    val birthday: LocalDate,
    val sex: Sex,
    val activity: ActivityLevel,
    val pace: Pace,
)

/** Why the suggestion is what it is. Only [PACE] is the full cut the owner asked for. */
enum class GoalReason { PACE, UNDERWEIGHT, AT_GOAL_WEIGHT, NO_SAFE_CUT, MINIMUM }

/** [calories] is null only for [GoalReason.NO_SAFE_CUT]. */
data class GoalSuggestion(val calories: Int?, val reason: GoalReason)

data class BodyNumbers(
    /** Rounded to one decimal, as shown. */
    val bmi: Double,
    val category: BmiCategory,
    val healthyLowLb: Double,
    val healthyHighLb: Double,
    val bmr: Int,
    /** Calories a day that keep the weight the same. */
    val maintenance: Int,
    val suggestion: GoalSuggestion,
)

/** 4 ft 0 in to 7 ft 11 in. */
val HEIGHT_RANGE_IN = 48..95

/** Where the adult BMI table and the BMR formula both apply. */
val AGE_RANGE = 20..80

private const val KG_PER_LB = 0.45359237
private const val CM_PER_INCH = 2.54
private const val HEALTHY_BMI_LOW = 18.5
private const val HEALTHY_BMI_HIGH = 25.0
private const val DAILY_CUT_PER_LB = 500
private const val HIGHEST_GOAL = 10_000

/** Someone born on Feb 29 turns a year older on Mar 1 in other years. */
fun ageOn(birthday: LocalDate, today: LocalDate): Int = ChronoUnit.YEARS.between(birthday, today).toInt()

/** Takes the BMI as shown, so the category always matches the number next to it. */
fun bmiCategory(shownBmi: Double): BmiCategory = when {
    shownBmi < 16 -> BmiCategory.SEVERE_THINNESS
    shownBmi < 17 -> BmiCategory.MODERATE_THINNESS
    shownBmi < HEALTHY_BMI_LOW -> BmiCategory.MILD_THINNESS
    shownBmi < HEALTHY_BMI_HIGH -> BmiCategory.NORMAL
    shownBmi < 30 -> BmiCategory.OVERWEIGHT
    shownBmi < 35 -> BmiCategory.OBESE_1
    shownBmi <= 40 -> BmiCategory.OBESE_2
    else -> BmiCategory.OBESE_3
}

/** Null when the age is outside [AGE_RANGE]. BMR is Mifflin-St Jeor. */
fun bodyNumbers(details: BodyDetails, weightLb: Double, goalWeightLb: Double?, today: LocalDate): BodyNumbers? {
    val age = ageOn(details.birthday, today)
    if (age !in AGE_RANGE) return null
    val kg = weightLb * KG_PER_LB
    val cm = details.heightIn * CM_PER_INCH
    val squareMeters = (cm / 100) * (cm / 100)
    val bmi = (kg / squareMeters * 10).roundToInt() / 10.0
    val bmr = 10 * kg + 6.25 * cm - 5 * age + if (details.sex == Sex.MALE) 5 else -161
    val maintenance = (bmr * details.activity.factor).roundToInt()
    return BodyNumbers(
        bmi = bmi,
        category = bmiCategory(bmi),
        healthyLowLb = HEALTHY_BMI_LOW * squareMeters / KG_PER_LB,
        healthyHighLb = HEALTHY_BMI_HIGH * squareMeters / KG_PER_LB,
        bmr = bmr.roundToInt(),
        maintenance = maintenance,
        suggestion = suggestGoal(details, bmi, maintenance, atGoalWeight = goalWeightLb != null && weightLb <= goalWeightLb),
    )
}

private fun suggestGoal(details: BodyDetails, bmi: Double, maintenance: Int, atGoalWeight: Boolean): GoalSuggestion {
    val minimum = details.sex.minimumCalories
    val cut = maintenance - (details.pace.lbPerWeek * DAILY_CUT_PER_LB).roundToInt()
    val (calories, reason) = when {
        bmi < HEALTHY_BMI_LOW -> maxOf(maintenance, minimum) to GoalReason.UNDERWEIGHT
        atGoalWeight -> maxOf(maintenance, minimum) to GoalReason.AT_GOAL_WEIGHT
        maintenance <= minimum -> return GoalSuggestion(null, GoalReason.NO_SAFE_CUT)
        cut < minimum -> minimum to GoalReason.MINIMUM
        else -> cut to GoalReason.PACE
    }
    return GoalSuggestion(calories.coerceAtMost(HIGHEST_GOAL), reason)
}
