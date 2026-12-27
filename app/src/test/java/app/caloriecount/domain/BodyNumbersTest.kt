package app.caloriecount.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class BodyNumbersTest {
    private val today = LocalDate.of(2026, 12, 26)
    private val person = BodyDetails(66, LocalDate.of(1995, 3, 4), Sex.MALE, ActivityLevel.LIGHT, Pace.ONE)
    private val olderWoman =
        BodyDetails(60, LocalDate.of(1950, 1, 1), Sex.FEMALE, ActivityLevel.SEDENTARY, Pace.ONE)

    private fun numbers(details: BodyDetails = person, lb: Double = 169.3, goalLb: Double? = null) =
        bodyNumbers(details, lb, goalLb, today)!!

    @Test fun matchesBmiPage() {
        val n = numbers(lb = 160.0)
        assertEquals(25.8, n.bmi, 0.0)
        assertEquals(BmiCategory.OVERWEIGHT, n.category)
        assertEquals(114.6, n.healthyLowLb, 0.05)
        assertEquals(154.9, n.healthyHighLb, 0.05)
    }

    @Test fun matchesBmrPage() {
        assertEquals(1666, numbers().bmr)
        assertEquals(
            listOf(1999, 2290, 2440, 2582, 2873, 3165),
            ActivityLevel.entries.map { numbers(person.copy(activity = it)).maintenance },
        )
    }

    @Test fun pacesCut500CaloriesAPound() {
        fun at(pace: Pace) = numbers(person.copy(pace = pace)).suggestion
        assertEquals(GoalSuggestion(2040, GoalReason.PACE), at(Pace.HALF))
        assertEquals(GoalSuggestion(1790, GoalReason.PACE), at(Pace.ONE))
        assertEquals(GoalSuggestion(1540, GoalReason.PACE), at(Pace.ONE_AND_HALF))
        assertEquals(GoalSuggestion(1500, GoalReason.MINIMUM), at(Pace.TWO))
    }

    @Test fun femaleFormula() = assertEquals(1500, numbers(person.copy(sex = Sex.FEMALE)).bmr)

    @Test fun categoryEdges() {
        val expected = mapOf(
            15.9 to BmiCategory.SEVERE_THINNESS, 16.0 to BmiCategory.MODERATE_THINNESS,
            16.9 to BmiCategory.MODERATE_THINNESS, 17.0 to BmiCategory.MILD_THINNESS,
            18.4 to BmiCategory.MILD_THINNESS, 18.5 to BmiCategory.NORMAL,
            24.9 to BmiCategory.NORMAL, 25.0 to BmiCategory.OVERWEIGHT,
            29.9 to BmiCategory.OVERWEIGHT, 30.0 to BmiCategory.OBESE_1,
            34.9 to BmiCategory.OBESE_1, 35.0 to BmiCategory.OBESE_2,
            40.0 to BmiCategory.OBESE_2, 40.1 to BmiCategory.OBESE_3,
        )
        assertEquals(expected, expected.mapValues { bmiCategory(it.key) })
    }

    @Test fun underweightHasNoCut() {
        val n = numbers(lb = 110.0)
        assertEquals(GoalSuggestion(n.maintenance, GoalReason.UNDERWEIGHT), n.suggestion)
        assertEquals(GoalSuggestion(1200, GoalReason.UNDERWEIGHT), numbers(olderWoman, 80.0).suggestion)
    }

    @Test fun goalWeightReached() {
        val stay = GoalSuggestion(2290, GoalReason.AT_GOAL_WEIGHT)
        assertEquals(stay, numbers(goalLb = 169.3).suggestion)
        assertEquals(stay, numbers(goalLb = 175.0).suggestion)
        assertEquals(GoalReason.PACE, numbers(goalLb = 160.0).suggestion.reason)
        assertEquals(GoalReason.UNDERWEIGHT, numbers(lb = 110.0, goalLb = 120.0).suggestion.reason)
    }

    @Test fun noSafeCut() =
        assertEquals(GoalSuggestion(null, GoalReason.NO_SAFE_CUT), numbers(olderWoman, 100.0).suggestion)

    @Test fun neverAboveTheHighestGoal() {
        val big = person.copy(heightIn = 95, activity = ActivityLevel.EXTREME, pace = Pace.HALF)
        assertEquals(GoalSuggestion(10000, GoalReason.PACE), numbers(big, 1000.0).suggestion)
    }

    @Test fun age() {
        val birthday = LocalDate.of(1995, 12, 26)
        assertEquals(31, ageOn(birthday, today))
        assertEquals(30, ageOn(birthday, today.minusDays(1)))
        val leapDay = LocalDate.of(2000, 2, 29)
        assertEquals(26, ageOn(leapDay, LocalDate.of(2027, 2, 28)))
        assertEquals(27, ageOn(leapDay, LocalDate.of(2027, 3, 1)))
    }

    @Test fun ageLimits() {
        fun at(age: Long) = bodyNumbers(person.copy(birthday = today.minusYears(age)), 169.3, null, today)
        assertNull(at(19))
        assertNotNull(at(20))
        assertNotNull(at(80))
        assertNull(at(81))
    }
}
