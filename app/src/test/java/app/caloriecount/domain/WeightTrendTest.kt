package app.caloriecount.domain

import app.caloriecount.data.db.WeightLog
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeightTrendTest {
    private fun log(id: Long, day: Int, lb: Double) = WeightLog(id = id, date = LocalDate.of(2026, 12, day), minuteOfDay = null, weightLb = lb)

    @Test fun ratesFromChangeAndSpan() {
        assertEquals(WeightRates(-0.7, -3.0), weightRates(-3.0, 30))
    }

    @Test fun ratesHiddenUnderSevenDays() {
        assertNull(weightRates(-1.0, 6))
        assertEquals(WeightRates(-1.0, -4.3), weightRates(-1.0, 7))
    }

    @Test fun ratesNullWithoutChange() {
        assertNull(weightRates(null, null))
    }

    @Test fun totalFromFirstAndLast() {
        assertEquals(-8.4, totalChangeLb(log(1, 1, 190.0), log(9, 20, 181.6))!!, 0.0)
    }

    @Test fun totalNullForOneWeighIn() {
        val only = log(1, 1, 190.0)
        assertNull(totalChangeLb(only, only))
        assertNull(totalChangeLb(null, null))
    }
}
