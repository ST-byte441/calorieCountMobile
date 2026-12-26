package app.caloriecount.domain

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

const val MAX_CALORIES = 20000

/** Calories as a label gives them ([calories] per [per] units) and how many units were eaten ([amount]). */
data class Serving(val calories: Int, val per: Double = 1.0, val amount: Double = 1.0) {
    /** Null when a number is out of range or the total is above [MAX_CALORIES]. */
    val total: Int?
        get() = if (calories > MAX_CALORIES) null else rawTotal()?.takeIf { it <= BigDecimal(MAX_CALORIES) }?.toInt()

    /** The total without the upper limit; null when a number makes no sense. */
    fun rawTotal(): BigDecimal? {
        if (calories < 0 || !per.isFinite() || !amount.isFinite() || per <= 0 || amount <= 0) return null
        return BigDecimal(calories).multiply(BigDecimal.valueOf(amount)).divide(BigDecimal.valueOf(per), 0, RoundingMode.HALF_UP)
    }

    /** The same food with [delta] more units, or null when that isn't a valid entry. */
    fun step(delta: Int): Serving? =
        copy(amount = tidyAmount(amount + delta)).takeIf { it.total != null }
}

fun roundAmount(value: Double): Double =
    if (value.isFinite()) BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble() else value

/** Fractions with denominators up to this are at least a millionth apart, so a stored number stands for only one of them. */
private const val MAX_DENOMINATOR = 999
private const val SAME_AMOUNT = 1e-9

private data class Fraction(val whole: Long, val top: Int, val bottom: Int)

/** The fraction in lowest terms that [value] stands for, or null when it isn't one the app can show. */
private fun fractionOf(value: Double): Fraction? {
    if (!value.isFinite() || value <= 0 || value > 1_000_000) return null
    val whole = floor(value)
    val rest = value - whole
    for (bottom in 1..MAX_DENOMINATOR) {
        val top = (rest * bottom).roundToInt()
        if (abs(rest - top.toDouble() / bottom) < SAME_AMOUNT) {
            // Just below a whole number, top and bottom are both 1.
            val f = if (top == bottom) Fraction(whole.toLong() + 1, 0, 1) else Fraction(whole.toLong(), top, bottom)
            return f.takeIf { it.whole > 0 || it.top > 0 }
        }
    }
    return null
}

/** Takes the tiny errors out of a sum, so that three thirds are 1. Anything but a fraction is rounded to 2 decimals. */
fun tidyAmount(value: Double): Double {
    val rounded = roundAmount(value)
    if (abs(value - rounded) < SAME_AMOUNT) return rounded
    val f = fractionOf(value) ?: return rounded
    return f.whole + f.top.toDouble() / f.bottom
}

private val fractionPattern = Regex("""(?:([0-9]{1,5})\s+)?([0-9]{1,3})/([0-9]{1,3})""")
private val amountPattern = Regex("""[0-9]{1,5}(\.[0-9]{0,2})?|\.[0-9]{1,2}""")

/** Blank means 1; null when [text] isn't a positive number with at most 2 decimals, or a fraction like 1/3 or 1 1/3. */
fun parseAmount(text: String): Double? {
    // Arabic, Hindi and other digits become 0-9, because toDouble() throws on them.
    val t = text.trim().map { if (it.isDigit()) '0' + it.digitToInt() else it }.joinToString("")
    if (t.isEmpty()) return 1.0
    fractionPattern.matchEntire(t)?.let { match ->
        val (whole, top, bottom) = match.destructured
        if (bottom.toInt() == 0) return null
        return tidyAmount((whole.toIntOrNull() ?: 0) + top.toDouble() / bottom.toInt()).takeIf { it > 0 }
    }
    return if (amountPattern.matches(t)) t.toDouble().takeIf { it > 0 } else null
}

/** Null unless all three make a valid entry. */
fun parseServing(calories: String, per: String, amount: String): Serving? {
    val serving = Serving(
        calories.trim().toIntOrNull() ?: return null,
        parseAmount(per) ?: return null,
        parseAmount(amount) ?: return null,
    )
    return serving.takeIf { it.total != null }
}

/**
 * "1 1/3", which can also be put back in a text field. Amounts with up to 2 decimals stay decimal, except halves,
 * quarters and fifths.
 */
fun formatAmount(value: Double): String {
    val f = fractionOf(value)
    return when {
        f == null || (roundAmount(value) == value && f.bottom !in listOf(1, 2, 4, 5)) ->
            BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
        f.top == 0 -> f.whole.toString()
        f.whole == 0L -> "${f.top}/${f.bottom}"
        else -> "${f.whole} ${f.top}/${f.bottom}"
    }
}

/** For the AI: a decimal, never a fraction. */
fun decimalAmount(value: Double): String =
    BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
