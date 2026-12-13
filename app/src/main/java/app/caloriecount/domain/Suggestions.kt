package app.caloriecount.domain

import app.caloriecount.data.db.FoodEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

fun normalizeName(name: String): String =
    name.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")

/** Builds a safe FTS4 MATCH expression; only letters, digits, `*` and spaces can reach MATCH. */
fun toFtsQuery(input: String): String? {
    if (input.trim().length < 2) return null
    val tokens = input.split(Regex("[^\\p{L}\\p{N}]+")).filter { t -> t.isNotEmpty() && t.all { it.isLetterOrDigit() } }
    if (tokens.isEmpty()) return null
    return tokens.joinToString(" ") { "$it*" }
}

data class Suggestion(val name: String, val calories: Int, val useCount: Int, val lastUsed: LocalDate)

fun buildSuggestions(
    entries: List<FoodEntry>,
    hidden: Set<String>,
    query: String?,
    today: LocalDate,
    limit: Int,
): List<Suggestion> {
    val prefix = query?.let { normalizeName(it) }?.takeIf { it.isNotEmpty() }
    return entries
        .groupBy { normalizeName(it.name) }
        .filterKeys { it !in hidden }
        .map { (_, group) ->
            val latest = group.maxWith(compareBy<FoodEntry>({ it.date }, { it.createdAt }))
            Suggestion(latest.name, latest.calories, group.size, latest.date)
        }
        .sortedWith(
            compareBy<Suggestion> { prefix == null || !normalizeName(it.name).startsWith(prefix) }
                .thenByDescending {
                    val days = ChronoUnit.DAYS.between(it.lastUsed, today).coerceAtLeast(0)
                    it.useCount / (1 + days / 14.0)
                }
                .thenBy { normalizeName(it.name) },
        )
        .take(limit)
}
