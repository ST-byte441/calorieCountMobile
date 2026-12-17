package app.caloriecount.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyTest {
    @Test fun timeWindowBoundaries() {
        val expected = listOf(
            359 to TimeOfDay.NIGHT, 360 to TimeOfDay.SUNRISE, 539 to TimeOfDay.SUNRISE,
            540 to TimeOfDay.MIDDAY, 779 to TimeOfDay.MIDDAY, 780 to TimeOfDay.AFTERNOON,
            899 to TimeOfDay.AFTERNOON, 900 to TimeOfDay.SUNSET,
            1079 to TimeOfDay.SUNSET, 1080 to TimeOfDay.NIGHT, 0 to TimeOfDay.NIGHT,
            1439 to TimeOfDay.NIGHT,
        )
        for ((minute, window) in expected) assertEquals("minute $minute", window, timeOfDay(minute))
    }

    @Test fun sunUpRange() {
        assertEquals(false, isSunUp(359))
        assertEquals(true, isSunUp(360))
        assertEquals(true, isSunUp(1079))
        assertEquals(false, isSunUp(1080))
    }

    @Test fun arcFractionEnds() {
        assertEquals(0f, arcFraction(360), 0f)
        assertEquals(0.5f, arcFraction(720), 0f)
        assertEquals(0f, arcFraction(1080), 0f)
        assertEquals(0.5f, arcFraction(0), 0f)
        assertEquals(1f, arcFraction(359), 0.01f)
    }

    @Test fun fullMoonOnNov24() {
        assertTrue(moonPhase(LocalDate.of(2026, 11, 24), 23 * 60, ZoneOffset.UTC).illuminated > 0.97)
    }

    @Test fun newMoonOnDec9() {
        assertTrue(moonPhase(LocalDate.of(2026, 12, 9), 12 * 60, ZoneOffset.UTC).illuminated < 0.03)
    }

    @Test fun waxingAfterNewMoon() {
        assertTrue(moonPhase(LocalDate.of(2026, 12, 12), 0, ZoneOffset.UTC).waxing)
    }

    @Test fun moonPhaseInDstGapDoesNotThrow() {
        val p = moonPhase(LocalDate.of(2026, 3, 8), 150, ZoneId.of("America/New_York"))
        assertTrue(p.illuminated in 0.0..1.0)
    }
}
