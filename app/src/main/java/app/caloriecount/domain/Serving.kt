package app.caloriecount.domain

import java.math.BigDecimal
import java.math.RoundingMode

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
        copy(amount = roundAmount(amount + delta)).takeIf { it.total != null }
}

fun roundAmount(value: Double): Double =
    if (value.isFinite()) BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble() else value

private val amountPattern = Regex("""[0-9]{1,5}(\.[0-9]{0,2})?|\.[0-9]{1,2}""")

/** Blank means 1; null when [text] isn't a positive number with at most 2 decimals. */
fun parseAmount(text: String): Double? {
    // Arabic, Hindi and other digits become 0-9, because toDouble() throws on them.
    val t = text.trim().map { if (it.isDigit()) '0' + it.digitToInt() else it }.joinToString("")
    if (t.isEmpty()) return 1.0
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

/** Plain digits without trailing zeros, so it can also be put back in a text field. */
fun formatAmount(value: Double): String = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
