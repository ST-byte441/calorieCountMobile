package app.caloriecount.domain

import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TagGroupsTest {
    private val all = DEFAULT_GROUPS.flatMap { it.tags }

    @Test fun defaultsAreThirtyTagsInFiveGroups() {
        assertEquals(listOf("Entrees", "Sides", "Snacks", "Desserts", "Beverages"), DEFAULT_GROUPS.map { it.name })
        assertEquals(30, all.map { it.second.lowercase() }.toSet().size)
        assertEquals(30, all.size)
        assertEquals(12, ORIGINAL_TAGS.size)
        assertTrue(all.containsAll(ORIGINAL_TAGS))
    }

    @Test fun onlyOriginalTagsHaveAGroup() {
        assertEquals("Entrees", originalGroupName("rice"))
        assertEquals("Snacks", originalGroupName("Fruit"))
        assertEquals("Beverages", originalGroupName("Coffee & tea"))
        assertNull(originalGroupName("Pizza"))
        assertNull(originalGroupName("Coffee"))
    }

    @Test fun shownOrderIsByGroupThenOldPlaceWithOtherLast() {
        val groups = listOf(FoodTagGroup(1, "Late", 1), FoodTagGroup(2, "Early", 0))
        val tags = listOf(
            FoodTag(1, "a", "None", 0), FoodTag(2, "a", "L", 1, 1), FoodTag(3, "a", "Gone", 2, 99),
            FoodTag(4, "a", "E2", 9, 2), FoodTag(5, "a", "E1", 4, 2),
        )
        val shown = inShownOrder(tags, groups)
        assertEquals(listOf("E1", "E2", "L", "None", "Gone"), shown.map { it.name })
        assertEquals(listOf(0, 1, 2, 3, 4), shown.map { it.position })
        assertEquals(listOf(2L, 2L, 1L, null, null), shown.map { it.groupId })
    }

    @Test fun missingDefaultsIgnoresCaseAndLeavesOutFullGroups() {
        val have = all.filter { it.second !in listOf("Soup", "Pizza") }.mapIndexed { i, (e, n) -> FoodTag(i + 1L, e, n.uppercase(), i) }
        val missing = missingDefaults(have)
        assertEquals(listOf("Entrees" to listOf("Pizza"), "Sides" to listOf("Soup")), missing.map { g -> g.name to g.tags.map { it.second } })
        assertEquals(emptyList<DefaultGroup>(), missingDefaults(all.mapIndexed { i, (e, n) -> FoodTag(i + 1L, e, n, i) }))
    }
}
