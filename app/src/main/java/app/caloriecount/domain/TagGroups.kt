package app.caloriecount.domain

import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup

/** Heading for tags without a group. It isn't stored, so no group can have this name. */
const val OTHER_GROUP = "Other"

/** A group a new database starts with, and its (emoji, name) tags in order. */
data class DefaultGroup(val name: String, val tags: List<Pair<String, String>>)

/** What a new database starts with. Every tag in [ORIGINAL_TAGS] must stay here, as updates and old backups are grouped by it. */
val DEFAULT_GROUPS: List<DefaultGroup> = listOf(
    DefaultGroup(
        "Entrees",
        listOf(
            "🍚" to "Rice", "🍜" to "Noodles", "🍞" to "Bread", "🍖" to "Meat", "🐟" to "Seafood", "🥚" to "Eggs & dairy",
            "🥗" to "Vegetables", "🍝" to "Pasta", "🍕" to "Pizza", "🍔" to "Burger", "🥪" to "Sandwich", "🌮" to "Tacos", "🍛" to "Curry",
        ),
    ),
    DefaultGroup("Sides", listOf("🍲" to "Soup", "🥬" to "Salad", "🍟" to "Fries", "🥔" to "Potatoes")),
    DefaultGroup("Snacks", listOf("🍪" to "Snack", "🍎" to "Fruit", "🥜" to "Nuts", "🍿" to "Chips & popcorn")),
    DefaultGroup("Desserts", listOf("🍰" to "Dessert", "🍦" to "Ice cream", "🍫" to "Chocolate & candy", "🥐" to "Pastry")),
    DefaultGroup("Beverages", listOf("🥤" to "Beverage", "☕" to "Coffee & tea", "🧃" to "Juice", "🥛" to "Milk", "🍺" to "Alcohol")),
)

/** The default group for one of [ORIGINAL_TAGS], ignoring case; null for any other name, which may be the owner's own tag. */
fun originalGroupName(tagName: String): String? {
    val original = ORIGINAL_TAGS.firstOrNull { it.second.equals(tagName, ignoreCase = true) } ?: return null
    return DEFAULT_GROUPS.first { original in it.tags }.name
}

/**
 * [tags] as the Tags screen lists them: group by group, tags without a group last, each group in its old order.
 * Positions are renumbered to match, and a group that isn't in [groups] is cleared.
 */
fun inShownOrder(tags: List<FoodTag>, groups: List<FoodTagGroup>): List<FoodTag> {
    val rank = groups.sortedWith(compareBy({ it.position }, { it.id })).withIndex().associate { it.value.id to it.index }
    return tags
        .map { if (it.groupId in rank) it else it.copy(groupId = null) }
        .sortedWith(compareBy({ rank[it.groupId] ?: Int.MAX_VALUE }, { it.position }, { it.id }))
        .mapIndexed { i, t -> t.copy(position = i) }
}

/** The default tags whose names aren't in [tags], ignoring case, under their groups. Groups with nothing missing are left out. */
fun missingDefaults(tags: List<FoodTag>): List<DefaultGroup> {
    val have = tags.map { it.name.lowercase() }.toSet()
    return DEFAULT_GROUPS
        .map { g -> g.copy(tags = g.tags.filter { it.second.lowercase() !in have }) }
        .filter { it.tags.isNotEmpty() }
}

/** A heading and the tags under it; null [group] is Other. */
data class TagSection(val group: FoodTagGroup?, val tags: List<FoodTag>) {
    val name: String get() = group?.name ?: OTHER_GROUP
}

/** Every group in order, even an empty one, then Other when it has tags. */
fun tagSections(tags: List<FoodTag>, groups: List<FoodTagGroup>): List<TagSection> {
    val ids = groups.map { it.id }.toSet()
    val byGroup = tags.groupBy { t -> t.groupId?.takeIf { it in ids } }
    return groups.map { TagSection(it, byGroup[it.id].orEmpty()) } + listOfNotNull(byGroup[null]?.let { TagSection(null, it) })
}
