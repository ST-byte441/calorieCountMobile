package app.caloriecount.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FormattersTest {
    private val d = LocalDate.of(2026, 12, 12)

    @Test fun dayHeader() = assertEquals("Sat, Dec 12", formatDayHeader(d))
    @Test fun shortDate() = assertEquals("12/12/2026", formatShortDate(d))
    @Test fun calories() = assertEquals("1,360", formatCalories(1360))
    @Test fun weight() = assertEquals("182.4 lb", formatWeight(182.4))
    @Test fun formatClock() {
        assertEquals("6:58 am", app.caloriecount.ui.format.formatClock(418))
        assertEquals("12:00 am", app.caloriecount.ui.format.formatClock(0))
        assertEquals("12:00 pm", app.caloriecount.ui.format.formatClock(720))
        assertEquals("9:30 pm", app.caloriecount.ui.format.formatClock(1290))
    }
    @Test fun left() = assertEquals("640 left", remainingText(1360, 2000))
    @Test fun over() = assertEquals("+250 over", remainingText(2250, 2000))
    @Test fun exactlyGoal() = assertEquals("0 left", remainingText(2000, 2000))

    @Test fun dayHeaderShowsYearOnlyWhenItDiffers() {
        val today = java.time.LocalDate.of(2027, 1, 3)
        org.junit.Assert.assertEquals("Sat, Jan 2", formatDayHeader(java.time.LocalDate.of(2027, 1, 2), today))
        org.junit.Assert.assertEquals("Thu, Dec 31, 2026", formatDayHeader(java.time.LocalDate.of(2026, 12, 31), today))
    }
}
