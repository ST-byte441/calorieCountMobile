package app.caloriecount.domain

import app.caloriecount.data.db.WeightLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class WeighInsTest {
    private val d1 = LocalDate.of(2026, 12, 11)
    private val d2 = LocalDate.of(2026, 12, 12)
    private fun log(id: Long, minute: Int?, date: LocalDate = d1) = WeightLog(id, date, minute, 180.0)

    @Test fun untimedComeFirstThenByTime() {
        val logs = listOf(log(5, 21 * 60 + 30), log(2, null), log(9, 6 * 60 + 45), log(3, null))
        assertEquals(listOf(2L, 3L, 9L, 5L), logs.sortedWith(weighInOrder).map { it.id })
    }

    @Test fun firstOfEachDayPicksFirstInOrder() {
        val logs = listOf(
            log(1, 600, d1), log(2, 300, d1), log(3, null, d1),
            log(4, 900, d2), log(5, 100, d2), log(6, 700, d2),
        )
        assertEquals(listOf(3L, 5L), firstOfEachDay(logs).map { it.id })
    }

    @Test fun lastOfDayEmptyIsNull() {
        assertNull(lastOfDay(emptyList()))
        assertEquals(5L, lastOfDay(listOf(log(5, 900), log(2, null), log(9, 100)))!!.id)
    }
}
