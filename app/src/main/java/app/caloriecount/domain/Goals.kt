package app.caloriecount.domain

import app.caloriecount.data.db.CalorieGoal
import java.time.LocalDate

const val DEFAULT_GOAL_CALORIES = 2000

fun goalFor(date: LocalDate, goals: List<CalorieGoal>): Int =
    goals.filter { !it.effectiveFrom.isAfter(date) }.maxByOrNull { it.effectiveFrom }?.calories
        ?: goals.minByOrNull { it.effectiveFrom }?.calories
        ?: DEFAULT_GOAL_CALORIES
