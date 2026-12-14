package app.caloriecount.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServingTest {
    @Test fun workedExamples() {
        assertEquals(625, parseServing("500", "4", "5")?.total)
        assertEquals(125, parseServing("500", "4", "")?.total)
        assertEquals(10, parseServing("5", "", "2")?.total)
        assertEquals(300, parseServing("300", "", "")?.total)
    }

    @Test fun roundsHalfUpFromTheLabel() {
        assertEquals(33, Serving(100, 3.0, 1.0).total)
        assertEquals(67, Serving(100, 3.0, 2.0).total)
        assertEquals(100, Serving(100, 3.0, 3.0).total)
        assertEquals(3, Serving(5, 2.0, 1.0).total)
    }

    @Test fun rejectsBadAmounts() {
        for (bad in listOf("0", "0.00", ".", "-1", "1,5", "1e3", "NaN", "1.234", "123456")) assertNull(bad, parseAmount(bad))
        assertEquals(1.5, parseAmount(" 1.5 "))
        assertEquals(0.5, parseAmount(".5"))
        assertEquals(1.0, parseAmount("  "))
    }

    /** Calories already accept these, and on Android a regex digit does too. */
    @Test fun acceptsDigitsFromOtherKeyboards() {
        assertEquals(5.0, parseAmount("٥"))
        assertEquals(1.5, parseAmount("१.५"))
        assertEquals(Serving(500, 4.0, 5.0), parseServing("٥٠٠", "٤", "٥"))
    }

    @Test fun caloriesAreRequired() {
        for (bad in listOf("", "abc", "-1", "20001")) assertNull(bad, parseServing(bad, "", ""))
    }

    @Test fun totalIsCapped() {
        assertEquals(20000, Serving(20000).total)
        assertNull(Serving(20000, 1.0, 2.0).total)
        assertNull(parseServing("20000", "", "2"))
        assertNull(Serving(20001, 2.0, 1.0).total)
        assertNull(Serving(5, 0.0, 1.0).total)
        assertNull(Serving(5, 1.0, Double.NaN).total)
    }

    @Test fun stepStopsAtTheLimits() {
        assertNull(Serving(5).step(-1))
        assertEquals(Serving(5, 1.0, 0.5), Serving(5, 1.0, 1.5).step(-1))
        assertEquals(Serving(500, 4.0, 6.0), Serving(500, 4.0, 5.0).step(1))
        assertNull(Serving(20000).step(1))
    }

    @Test fun steppingKeepsTwoDecimals() {
        var s: Serving? = Serving(5, 1.0, 1.1)
        repeat(3) { s = s?.step(1) }
        assertEquals(4.1, s!!.amount, 0.0)
        assertEquals("4.1", formatAmount(s!!.amount))
    }

    @Test fun formatsAmounts() {
        assertEquals(listOf("5", "1.5", "0.25", "1000"), listOf(5.0, 1.5, 0.25, 1000.0).map(::formatAmount))
    }
}
