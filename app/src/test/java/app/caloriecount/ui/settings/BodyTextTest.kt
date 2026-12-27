package app.caloriecount.ui.settings

import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BmiCategory
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.GoalReason
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Sex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone

class BodyTextTest {
    private val details = BodyDetails(66, LocalDate.of(1995, 3, 4), Sex.MALE, ActivityLevel.LIGHT, Pace.TWO)

    @Test fun labels() {
        assertEquals(
            listOf(
                "Severe thinness", "Moderate thinness", "Mild thinness", "Normal", "Overweight",
                "Obese class I", "Obese class II", "Obese class III",
            ),
            BmiCategory.entries.map { it.label },
        )
        assertEquals(
            listOf(
                "Sedentary: little or no exercise", "Exercise 1-3 times/week", "Exercise 4-5 times/week",
                "Daily exercise, or intense exercise 3-4 times/week", "Intense exercise 6-7 times/week",
                "Very intense exercise daily, or physical job",
            ),
            ActivityLevel.entries.map { it.label },
        )
        assertEquals(listOf("0.5", "1", "1.5", "2"), Pace.entries.map { it.label })
    }

    @Test fun reasons() {
        assertNull(reasonText(GoalReason.PACE, details))
        assertEquals(
            "Your BMI is below the healthy range, so this doesn't include a cut.", reasonText(GoalReason.UNDERWEIGHT, details),
        )
        assertEquals("You've reached your goal weight, so this keeps you there.", reasonText(GoalReason.AT_GOAL_WEIGHT, details))
        assertEquals("There's no safe cut to suggest at your size and activity.", reasonText(GoalReason.NO_SAFE_CUT, details))
        assertEquals("1,500 is the lowest we suggest, so you'd lose less than 2 lb a week.", reasonText(GoalReason.MINIMUM, details))
        assertEquals(
            "1,200 is the lowest we suggest, so you'd lose less than 0.5 lb a week.",
            reasonText(GoalReason.MINIMUM, details.copy(sex = Sex.FEMALE, pace = Pace.HALF)),
        )
    }

    /** The picker works in UTC, so the phone's own zone must not move the day. */
    @Test fun pickedBirthdayIsTheSameDayWestOfUtc() {
        val saved = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val day = LocalDate.of(1995, 3, 4)
            assertEquals(day, birthdayFromPicker(Instant.parse("1995-03-04T00:00:00Z").toEpochMilli()))
            assertEquals(day, birthdayFromPicker(birthdayToPicker(day)))
        } finally {
            TimeZone.setDefault(saved)
        }
    }
}
