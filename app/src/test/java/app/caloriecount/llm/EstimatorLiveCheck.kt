package app.caloriecount.llm

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Checks that the real model follows [EstimatorPrompt]. Skipped unless ANTHROPIC_API_KEY is set, because it
 * needs the network and uses paid credit. See DEVELOPMENT.md.
 */
class EstimatorLiveCheck {
    private fun check(description: String, rule: String, ok: (List<EstimatedItem>) -> Boolean) {
        val key = System.getenv("ANTHROPIC_API_KEY")
        assumeTrue("ANTHROPIC_API_KEY is not set", !key.isNullOrBlank())
        val result = runBlocking { AnthropicCalorieEstimator(apiKey = { key }).estimate(description) }
        println("$description -> $result")
        assertTrue("expected $rule, got $result", result is EstimateResult.Success && ok(result.items))
    }

    private val EstimatedItem.total get() = serving.total ?: -1

    @Test fun counted() = check("2 slices of pepperoni pizza", "1 item, amount 2, no count in the name") {
        it.size == 1 && it[0].serving.amount == 2.0 && "2" !in it[0].name
    }

    @Test fun label() = check("dumplings, 500 cal for 4, had 5", "500 per 4, amount 5") {
        it.size == 1 && it[0].serving.run { calories == 500 && per == 4.0 && amount == 5.0 && total == 625 }
    }

    @Test fun measured() = check("1.5 cups of cooked rice", "1 item, amount 1, size in the name") {
        it.size == 1 && it[0].serving.amount == 1.0 && "1.5" in it[0].name
    }

    @Test fun several() = check("a burger and fries", "2 items, each amount 1") {
        it.size == 2 && it.all { item -> item.serving.amount == 1.0 }
    }

    @Test fun vague() = check("some almonds", "1 item, 50 to 600 Cal") { it.size == 1 && it[0].total in 50..600 }

    @Test fun cups() = check("3 cups of black coffee", "1 item, amount 3, under 50 Cal") {
        it.size == 1 && it[0].serving.amount == 3.0 && it[0].total in 0..49
    }
}
