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
        assertEquals(listOf("5", "4.1", "0.33", "0.1", "1000"), listOf(5.0, 4.1, 0.33, 0.1, 1000.0).map(::formatAmount))
    }

    /** What's after the slash is the whole denominator: 1/42 isn't 1/4 × 2. */
    @Test fun fractionsOfADish() {
        fun total(amount: String) = parseServing("1060", "", amount)?.total
        assertEquals(353, total("1/3"))
        assertEquals(707, total("2/3"))
        assertEquals(25, total("1/42"))
        assertEquals(8, total("1/132"))
        assertEquals(265, total("1/4"))
        assertEquals(1590, total("3/2"))
        assertEquals(1000, parseServing("500", "1/2", "")?.total)
    }

    @Test fun fractionsAreShownInLowestTerms() {
        val shown = mapOf(
            "1/3" to "1/3", "1/132" to "1/132", "11/42" to "11/42", "1 1/42" to "1 1/42", " 1  1/3 " to "1 1/3", "3/2" to "1 1/2",
            "2/4" to "1/2", "4/2" to "2", "0.5" to "1/2", "1.5" to "1 1/2", "0.25" to "1/4", "0.2" to "1/5", "1/10" to "0.1",
            "1/8" to "1/8", "999/999" to "1", "99999 998/999" to "99999 998/999", "١/٣" to "1/3",
        )
        for ((typed, expected) in shown) assertEquals(typed, expected, parseAmount(typed)?.let(::formatAmount))
    }

    @Test fun rejectsBadFractions() {
        for (bad in listOf("1/0", "0/3", "1/", "/3", "/", "1/1000", "1000/3", "1/2/3", "1.5/2", "1/2.5", "-1/3", "1 1", "1 /3", "1/3 1")) {
            assertNull(bad, parseAmount(bad))
        }
    }

    /** Reopening and saving an entry must not change its amount. */
    @Test fun everyFractionCanBeTypedBack() {
        for (d in 1..999) for (n in setOf(1, d / 2, d - 1, d).filter { it > 0 }) for (whole in listOf(0, 7, 99998)) {
            val value = parseAmount("$whole $n/$d")!!
            assertEquals(whole + n.toDouble() / d, value, 1e-9)
            assertEquals("$whole $n/$d", value, parseAmount(formatAmount(value))!!, 0.0)
        }
    }

    @Test fun everyTwoDecimalAmountCanBeTypedBack() {
        for (i in 1..2000) {
            val value = i / 100.0
            assertEquals(value, parseAmount(formatAmount(value))!!, 0.0)
        }
    }

    @Test fun steppingKeepsFractions() {
        val start = parseServing("1060", "", "1/3")!!
        assertNull(start.step(-1))
        var s = start
        repeat(5) { s = s.step(1)!! }
        assertEquals("5 1/3", formatAmount(s.amount))
        repeat(5) { s = s.step(-1)!! }
        assertEquals(start, s)
    }

    @Test fun tidiesSums() {
        assertEquals(1.0, tidyAmount(1.0 / 3 + 1.0 / 3 + 1.0 / 3), 0.0)
        assertEquals(0.3, tidyAmount(0.1 + 0.2), 0.0)
        // 1/997 + 1/991 has no denominator up to 999.
        assertEquals(0.5, tidyAmount(0.5 + 1.0 / 997 / 991), 0.0)
    }
}
