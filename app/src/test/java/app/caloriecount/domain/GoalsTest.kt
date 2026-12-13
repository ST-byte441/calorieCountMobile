package app.caloriecount.domain

import app.caloriecount.data.db.CalorieGoal
import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals

class GoalsTest {
    private val goals = listOf(
        CalorieGoal(LocalDate.of(2026, 12, 1), 2000),
        CalorieGoal(LocalDate.of(2026, 12, 10), 1800),
    )

    @Test fun beforeFirstUsesEarliest() = assertEquals(2000, goalFor(LocalDate.of(2026, 11, 20), goals))
    @Test fun dayBeforeChange() = assertEquals(2000, goalFor(LocalDate.of(2026, 12, 9), goals))
    @Test fun onChangeDay() = assertEquals(1800, goalFor(LocalDate.of(2026, 12, 10), goals))
    @Test fun afterChange() = assertEquals(1800, goalFor(LocalDate.of(2026, 12, 12), goals))
    @Test fun noGoalsDefault() = assertEquals(2000, goalFor(LocalDate.of(2026, 12, 12), emptyList()))
}
